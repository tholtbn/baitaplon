package com.auction.application.support;

import com.auction.application.port.IdGenerator;
import java.util.concurrent.atomic.AtomicInteger;

/** Sinh id "id-1", "id-2"... theo thứ tự. */
public final class SequentialIdGenerator implements IdGenerator {

    private final AtomicInteger counter = new AtomicInteger();

    @Override
    public String newId() {
        return "id-" + counter.incrementAndGet();
    }
}
