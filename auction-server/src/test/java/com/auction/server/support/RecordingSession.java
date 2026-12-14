package com.auction.server.support;

import com.auction.server.network.ClientSession;
import com.auction.server.network.SessionRegistry;
import java.net.Socket;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

/** Session giả: ghi lại các dòng được gửi thay vì ghi ra socket. */
public final class RecordingSession extends ClientSession {

    public final List<String> sentLines = new CopyOnWriteArrayList<>();

    public RecordingSession(SessionRegistry registry) {
        super(new Socket(), registry, null);
    }

    @Override
    public void sendLine(String line) {
        sentLines.add(line);
    }
}
