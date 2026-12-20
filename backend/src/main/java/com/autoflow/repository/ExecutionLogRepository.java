package com.autoflow.repository;

import com.autoflow.model.ExecutionLog;
import java.util.List;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface ExecutionLogRepository extends MongoRepository<ExecutionLog, String> {

    List<ExecutionLog> findByExecutionIdOrderByTimestampAsc(String executionId);
}
