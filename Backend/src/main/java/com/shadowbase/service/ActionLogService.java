package com.shadowbase.service;

import com.shadowbase.model.ActionLog;
import com.shadowbase.repository.ActionLogRepository;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;

@Service
public class ActionLogService {

    private final ActionLogRepository repository;

    public ActionLogService(ActionLogRepository repository) {
        this.repository = repository;
    }

    public ActionLog log(String actionType, String module, String target, String status, String description) {
        ActionLog entry = new ActionLog();
        entry.setActionType(actionType);
        entry.setModule(module);
        entry.setTarget(target != null ? target : "SYSTEM");
        entry.setStatus(status != null ? status : "INFO");
        entry.setDescription(description != null && description.length() > 490
                ? description.substring(0, 487) + "..."
                : description);
        entry.setOccurredAt(Instant.now());
        return repository.save(entry);
    }

    public List<ActionLog> getRecentActions() {
        return repository.findTop100ByOrderByOccurredAtDesc();
    }

    public void clearActions() {
        repository.deleteAll();
    }
}
