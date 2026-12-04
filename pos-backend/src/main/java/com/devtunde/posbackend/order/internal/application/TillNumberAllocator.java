package com.devtunde.posbackend.order.internal.application;

import com.devtunde.posbackend.order.internal.domain.TillSequence;
import com.devtunde.posbackend.order.internal.persistence.TillSequenceRepository;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Component
public class TillNumberAllocator {

    private final TillSequenceRepository tillSequenceRepository;

    public TillNumberAllocator(TillSequenceRepository tillSequenceRepository) {
        this.tillSequenceRepository = tillSequenceRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public String mint() {

        tillSequenceRepository.increment();
        TillSequence sequence = tillSequenceRepository.findById(1).orElseThrow(() -> new IllegalStateException("Till sequence row is missing."));

        return "T-" + String.format("%06d", sequence.getCurrentValue());
    }
}
