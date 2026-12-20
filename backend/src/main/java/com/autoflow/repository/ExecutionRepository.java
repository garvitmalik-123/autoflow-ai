package com.autoflow.repository;

import com.autoflow.model.Execution;
import com.autoflow.model.ExecutionStatus;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ExecutionRepository extends MongoRepository<Execution, String> {

    Optional<Execution> findByIdAndUserId(String id, String userId);

    boolean existsByIdAndUserId(String id, String userId);

    Page<Execution> findByUserId(String userId, Pageable pageable);

    Page<Execution> findByUserIdAndStatus(String userId, ExecutionStatus status, Pageable pageable);

    Page<Execution> findByUserIdAndWorkflowId(String userId, String workflowId, Pageable pageable);

    Page<Execution> findByUserIdAndWorkflowIdAndStatus(
            String userId, String workflowId, ExecutionStatus status, Pageable pageable);

    long countByUserIdAndStatus(String userId, ExecutionStatus status);

    long countByUserId(String userId);
}
