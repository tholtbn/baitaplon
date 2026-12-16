package com.auction.server;

import static org.junit.jupiter.api.Assertions.assertEquals;

import com.auction.contract.protocol.MessageType;
import com.auction.server.support.TestServer;
import java.util.EnumSet;
import java.util.Set;
import org.junit.jupiter.api.Test;

class ServerBootstrapTest {

    @Test
    void everyMessageTypeOfTheContractHasAHandler() throws Exception {
        try (TestServer server = new TestServer()) {
            Set<MessageType> missing = EnumSet.allOf(MessageType.class);
            missing.removeAll(server.dispatcher().registeredTypes());
            assertEquals(Set.of(), missing, "lệnh trong contract chưa có handler ở server");
        }
    }
}
