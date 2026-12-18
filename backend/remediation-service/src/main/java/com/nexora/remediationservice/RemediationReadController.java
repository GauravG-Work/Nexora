package com.nexora.remediationservice;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v1")
public class RemediationReadController {
    private final JdbcTemplate db;
    public RemediationReadController(JdbcTemplate db) { this.db=db; }
    @GetMapping("/incidents/{id}/recommendations")
    @PreAuthorize("hasAnyRole('VIEWER','OPERATOR','APPROVER','ADMIN')")
    public List<Map<String,Object>> recommendations(@PathVariable UUID id) {
        return db.queryForList("SELECT id,action_type,target_service,namespace,parameters::text AS parameters,risk_level,status,created_at FROM nexora_remediation.actions WHERE incident_id=? ORDER BY created_at DESC",id);
    }
}

