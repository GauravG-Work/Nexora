package com.nexora.monitoringservice;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.DecimalMax;
import java.util.UUID;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1/detection-rules")
public class RulesController {
    private final JdbcTemplate db;
    public RulesController(JdbcTemplate db) { this.db=db; }
    public record RuleConfiguration(@NotNull UUID serviceId, @NotNull @DecimalMin("0.0") @DecimalMax("1.0") Double errorRateThreshold) {}
    public record RuleInput(@NotBlank @Size(max=120) String name, @NotNull @Valid RuleConfiguration configuration, boolean enabled) {}
    @GetMapping
    @PreAuthorize("hasAnyRole('VIEWER','OPERATOR','APPROVER','ADMIN')")
    public List<Map<String,Object>> list() {
        return db.queryForList("SELECT id,name,configuration::text AS configuration,enabled,created_at FROM nexora_monitoring.detection_rules ORDER BY name");
    }
    @PostMapping
    @PreAuthorize("hasAnyRole('OPERATOR','ADMIN')")
    public Map<String,Object> create(@Valid @RequestBody RuleInput input) throws com.fasterxml.jackson.core.JsonProcessingException {
        String config = new com.fasterxml.jackson.databind.ObjectMapper().writeValueAsString(input.configuration());
        return db.queryForMap("INSERT INTO nexora_monitoring.detection_rules(name,configuration,enabled) VALUES (?,?::jsonb,?) RETURNING id,name,configuration::text AS configuration,enabled",
            input.name(),config,input.enabled());
    }
}

