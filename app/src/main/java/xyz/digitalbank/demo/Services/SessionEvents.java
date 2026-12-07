package xyz.digitalbank.demo.Services;

import androidx.lifecycle.LiveData;
import androidx.lifecycle.MutableLiveData;

/** Session-level events raised from the networking layer (any thread) and observed by MainActivity. */
public final class SessionEvents {

    private static final MutableLiveData<Event> SESSION_EXPIRED = new MutableLiveData<>();

    private SessionEvents() {
    }

    /** Emits when the bank API rejected the session (HTTP 401) and the stored session has been cleared. */
    public static LiveData<Event> sessionExpired() {
        return SESSION_EXPIRED;
    }

    static void notifySessionExpired() {
        SESSION_EXPIRED.postValue(new Event());
    }

    /** One-shot wrapper so a re-subscribing observer (e.g. after rotation) does not handle the same event twice. */
    public static final class Event {
        private boolean handled;

        public synchronized boolean markHandled() {
            if (handled) {
                return false;
            }
            handled = true;
            return true;
        }
    }
}
