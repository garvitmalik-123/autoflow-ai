package com.autoflow.repository;

import com.autoflow.model.Workflow;
import java.util.List;
import java.util.Optional;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface WorkflowRepository extends MongoRepository<Workflow, String> {

    List<Workflow> findByUserIdOrderByUpdatedAtDesc(String userId);

    Optional<Workflow> findByIdAndUserId(String id, String userId);

    Optional<Workflow> findByWebhookToken(String webhookToken);

    List<Workflow> findByActiveTrue();

    long countByUserId(String userId);
}
