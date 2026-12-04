package com.devtunde.posbackend.order.internal.persistence;

import com.devtunde.posbackend.order.internal.domain.TillSequence;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.transaction.annotation.Transactional;

public interface TillSequenceRepository extends JpaRepository<TillSequence, Integer> {

    @Modifying
    @Transactional
    @Query("update TillSequence s set s.currentValue = s.currentValue + 1 where s.id =1")
    long increment();
}
