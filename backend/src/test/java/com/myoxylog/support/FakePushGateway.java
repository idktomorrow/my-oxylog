package com.myoxylog.support;

import java.util.ArrayList;
import java.util.List;

import com.myoxylog.reminder.PushGateway;
import com.myoxylog.reminder.PushSubscription;

/** Records notifications instead of sending them, so tests never reach a real push service. */
public class FakePushGateway implements PushGateway {

    public record Sent(String endpoint, String title, String body) {}

    private final List<Sent> sent = new ArrayList<>();
    private volatile Result result = Result.SENT;

    @Override
    public synchronized Result send(PushSubscription to, String title, String body) {
        if (result == Result.SENT) sent.add(new Sent(to.endpoint(), title, body));
        return result;
    }

    public synchronized List<Sent> sent() {
        return List.copyOf(sent);
    }

    public void answer(Result result) {
        this.result = result;
    }

    public synchronized void reset() {
        sent.clear();
        result = Result.SENT;
    }
}
