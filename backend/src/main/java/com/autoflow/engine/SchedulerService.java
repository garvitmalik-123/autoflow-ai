package com.autoflow.engine;

import com.autoflow.model.NodeType;
import com.autoflow.model.TriggerType;
import com.autoflow.model.Workflow;
import com.autoflow.model.WorkflowNode;
import com.autoflow.repository.WorkflowRepository;
import com.autoflow.service.ExecutionService;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Service;

/**
 * Polls active workflows with a schedule trigger and queues an execution when their cron is due.
 * A Redis lock per (workflow, fire time) guarantees a single run even with several backend instances.
 */
@Service
public class SchedulerService {

    private static final Logger log = LoggerFactory.getLogger(SchedulerService.class);

    private final WorkflowRepository workflows;
    private final ExecutionService executionService;
    private final RedisLockService locks;

    public SchedulerService(WorkflowRepository workflows, ExecutionService executionService, RedisLockService locks) {
        this.workflows = workflows;
        this.executionService = executionService;
        this.locks = locks;
    }

    @Scheduled(fixedDelayString = "${autoflow.scheduler.poll-interval-ms}", initialDelay = 10_000)
    public void tick() {
        try {
            Instant now = Instant.now();
            for (Workflow workflow : workflows.findByActiveTrue()) {
                runIfDue(workflow, now);
            }
        } catch (RuntimeException e) {
            log.error("Scheduler tick failed", e);
        }
    }

    void runIfDue(Workflow workflow, Instant now) {
        WorkflowNode trigger = workflow.getNodes().stream()
                .filter(n -> n.getType() == NodeType.SCHEDULE_TRIGGER)
                .findFirst()
                .orElse(null);
        if (trigger == null || !(trigger.getConfig().get("cron") instanceof String cron)
                || !CronExpression.isValidExpression(cron)) {
            return;
        }

        ZoneId zone = ZoneId.systemDefault();
        Instant base = workflow.getLastScheduledRun() != null ? workflow.getLastScheduledRun() : workflow.getUpdatedAt();
        if (base == null) {
            base = workflow.getCreatedAt();
        }
        ZonedDateTime next = CronExpression.parse(cron).next(base.atZone(zone));
        if (next == null || next.toInstant().isAfter(now)) {
            return;
        }

        String lockKey = "schedule:" + workflow.getId() + ":" + next.toEpochSecond();
        if (locks.tryLock(lockKey, Duration.ofMinutes(10)) == null) {
            return; // another instance already fired this schedule slot
        }
        workflow.setLastScheduledRun(now);
        workflows.save(workflow);
        executionService.queue(workflow, TriggerType.SCHEDULE, Map.of("scheduledFor", next.toString()));
        log.info("Scheduled run queued for workflow {}", workflow.getId());
    }
}
