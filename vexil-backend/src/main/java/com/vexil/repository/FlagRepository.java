package com.vexil.repository;

import com.vexil.model.Flag;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import java.util.Optional;
import java.util.UUID;

public interface FlagRepository extends JpaRepository<Flag, UUID> {
    Optional<Flag> findByKey(String key);
    
    @Query("SELECT f FROM Flag f LEFT JOIN FETCH f.rules WHERE f.key = :key")
    Optional<Flag> findByKeyWithRules(@Param("key") String key);
    
    boolean existsByKey(String key);
}
