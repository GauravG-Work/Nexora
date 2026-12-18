package com.nexora.incidentservice;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1")
public class IncidentController {
    private final JdbcTemplate db;
    public IncidentController(JdbcTemplate db) { this.db = db; }

    public record ServiceInput(@NotBlank @Size(max=120) String name,
                               @NotBlank @Size(max=80) String environment,
                               @Size(max=120) String version) {}
    public record IncidentInput(@NotBlank @Size(max=300) String title,
                                @Pattern(regexp="SEV[1-4]") @NotNull String severity,
                                @NotNull UUID serviceId, UUID correlationId) {}
    public record StatusInput(@NotNull @Pattern(regexp="OPEN|INVESTIGATING|RESOLVED") String status) {}
    public record Incident(UUID id, String title, String severity, String status, UUID serviceId,
                           UUID correlationId, OffsetDateTime createdAt, OffsetDateTime resolvedAt) {}

    private static final String COLUMNS = "id,title,severity,status,primary_service_id,correlation_id,created_at,resolved_at";
    private Incident map(java.sql.ResultSet rs, int row) throws java.sql.SQLException {
        return new Incident(rs.getObject("id", UUID.class), rs.getString("title"), rs.getString("severity"),
            rs.getString("status"), rs.getObject("primary_service_id", UUID.class),
            rs.getObject("correlation_id", UUID.class), rs.getObject("created_at", OffsetDateTime.class),
            rs.getObject("resolved_at", OffsetDateTime.class));
    }
    private Incident find(UUID id) {
        return db.query("SELECT "+COLUMNS+" FROM nexora_incident.incidents WHERE id=?", this::map, id)
            .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Incident not found"));
    }

    @GetMapping("/services")
    @PreAuthorize("hasAnyRole('VIEWER','OPERATOR','APPROVER','ADMIN')")
    public List<Map<String,Object>> services() {
        return db.queryForList("SELECT id,name,environment,version FROM nexora_incident.services ORDER BY name,environment");
    }
    @PostMapping("/services")
    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    public Map<String,Object> register(@Valid @RequestBody ServiceInput input) {
        return db.queryForMap("INSERT INTO nexora_incident.services(name,environment,version) VALUES (?,?,?) RETURNING id,name,environment,version",
            input.name(), input.environment(), input.version());
    }
    @GetMapping("/incidents")
    @PreAuthorize("hasAnyRole('VIEWER','OPERATOR','APPROVER','ADMIN')")
    public List<Incident> list(@RequestParam(defaultValue="0") int page, @RequestParam(defaultValue="50") int size,
                               @RequestParam(required=false) String status) {
        if (page < 0 || page > 100000 || size < 1 || size > 100 ||
            (status != null && !List.of("OPEN","INVESTIGATING","RESOLVED").contains(status)))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid pagination or status");
        return db.query("SELECT "+COLUMNS+" FROM nexora_incident.incidents WHERE (?::text IS NULL OR status=?) ORDER BY created_at DESC,id LIMIT ? OFFSET ?",
            this::map, status, status, size, (long)page*size);
    }
    @GetMapping("/incidents/{id}")
    @PreAuthorize("hasAnyRole('VIEWER','OPERATOR','APPROVER','ADMIN')")
    public Incident get(@PathVariable UUID id) { return find(id); }

    @PostMapping("/incidents")
    @ResponseStatus(HttpStatus.CREATED)
    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @Transactional
    public Incident create(@Valid @RequestBody IncidentInput input,
                           @RequestHeader("Idempotency-Key") UUID key) {
        UUID correlation = input.correlationId() == null ? UUID.randomUUID() : input.correlationId();
        List<UUID> inserted = db.query("INSERT INTO nexora_incident.incidents(title,severity,primary_service_id,correlation_id,creation_key) "+
            "VALUES (?,?,?,?,?) ON CONFLICT (creation_key) DO NOTHING RETURNING id",
            (rs,n) -> rs.getObject(1,UUID.class), input.title(),input.severity(),input.serviceId(),correlation,key);
        if (!inserted.isEmpty()) {
            UUID id = inserted.getFirst();
            db.update("INSERT INTO nexora_incident.incident_events(incident_id,event_type) VALUES (?,'CREATED')", id);
            return find(id);
        }
        UUID id = db.queryForObject("SELECT id FROM nexora_incident.incidents WHERE creation_key=?", UUID.class, key);
        Incident existing = find(id);
        if (!existing.title().equals(input.title()) || !existing.severity().equals(input.severity()) ||
            !existing.serviceId().equals(input.serviceId()) ||
            (input.correlationId()!=null && !existing.correlationId().equals(input.correlationId())))
            throw new ResponseStatusException(HttpStatus.CONFLICT, "Idempotency key reused for a different request");
        return existing;
    }
    @PatchMapping("/incidents/{id}/status")
    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @Transactional
    public Incident status(@PathVariable UUID id, @Valid @RequestBody StatusInput input, Authentication actor) {
        find(id);
        db.update("UPDATE nexora_incident.incidents SET status=?, resolved_at=CASE WHEN ?='RESOLVED' THEN COALESCE(resolved_at,now()) ELSE NULL END WHERE id=?",
            input.status(),input.status(),id);
        db.update("INSERT INTO nexora_incident.incident_events(incident_id,event_type,payload) VALUES (?,'STATUS_CHANGED',jsonb_build_object('status',?::text,'actor',?::text))",
            id,input.status(),actor.getName());
        return find(id);
    }
    @GetMapping("/incidents/{id}/evidence")
    @PreAuthorize("hasAnyRole('VIEWER','OPERATOR','APPROVER','ADMIN')")
    public List<Map<String,Object>> evidence(@PathVariable UUID id) {
        find(id);
        return db.queryForList("SELECT e.* FROM nexora_incident.evidence e JOIN nexora_incident.investigations i ON i.id=e.investigation_id WHERE i.incident_id=? ORDER BY e.observed_at",id);
    }
    @GetMapping("/incidents/{id}/investigation")
    @PreAuthorize("hasAnyRole('VIEWER','OPERATOR','APPROVER','ADMIN')")
    public List<Map<String,Object>> investigations(@PathVariable UUID id) {
        find(id);
        return db.queryForList("SELECT id,status,report,created_at FROM nexora_incident.investigations WHERE incident_id=? ORDER BY created_at DESC",id);
    }
    @PostMapping("/incidents/{id}/investigate")
    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    @Transactional
    public Map<String,Object> investigate(@PathVariable UUID id) {
        List<UUID> locked = db.query("SELECT id FROM nexora_incident.incidents WHERE id=? FOR UPDATE", (rs,n)->rs.getObject(1,UUID.class),id);
        if (locked.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Incident not found");
        List<Map<String,Object>> pending = db.queryForList("SELECT id,status FROM nexora_incident.investigations WHERE incident_id=? AND status IN ('PENDING','RUNNING') ORDER BY created_at DESC LIMIT 1",id);
        if (!pending.isEmpty()) return pending.getFirst();
        return db.queryForMap("INSERT INTO nexora_incident.investigations(incident_id,status) VALUES (?,'PENDING') RETURNING id,status",id);
    }
}

