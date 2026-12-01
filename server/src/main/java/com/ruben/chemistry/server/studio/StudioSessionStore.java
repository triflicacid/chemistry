package com.ruben.chemistry.server.studio;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class StudioSessionStore
{
    /** How long a session survives the connection that was holding it. */
    public static final Duration DEFAULT_GRACE = Duration.ofMinutes(5);

    private final Duration grace;
    private final Clock clock;
    private final Map<String, Entry> sessions = new LinkedHashMap<>();

    public StudioSessionStore()
    {
        this(DEFAULT_GRACE, Clock.systemUTC());
    }

    /** @throws IllegalArgumentException if {@code grace} is negative */
    public StudioSessionStore(Duration grace, Clock clock)
    {
        if (grace.isNegative())
        {
            throw new IllegalArgumentException("grace cannot be negative, but was " + grace);
        }

        this.grace = grace;
        this.clock = clock;
    }

    /** @throws IllegalArgumentException if a session of that ID is already held */
    public void add(StudioSession session, String holder)
    {
        synchronized (sessions)
        {
            sweep();
            if (sessions.containsKey(session.sessionId()))
            {
                throw new IllegalArgumentException("A session is already held as '" + session.sessionId() + "'");
            }

            sessions.put(session.sessionId(), new Entry(session, holder));
        }
    }

    /** @throws IllegalArgumentException if no session of that ID is held */
    public void replace(StudioSession session)
    {
        synchronized (sessions)
        {
            sweep();
            Entry entry = sessions.get(session.sessionId());
            if (entry == null)
            {
                throw new IllegalArgumentException("No session is held as '" + session.sessionId() + "'");
            }

            entry.session = session;
        }
    }

    /** The session, if it is still held. */
    public Optional<StudioSession> find(String sessionId)
    {
        synchronized (sessions)
        {
            sweep();
            Entry entry = sessions.get(sessionId);
            return Optional.ofNullable(entry).map(Entry::session);
        }
    }

    /** Marks a connection as holding the session, ending its grace window. */
    public void attach(String sessionId, String holder)
    {
        synchronized (sessions)
        {
            Entry entry = sessions.get(sessionId);
            if (entry != null)
            {
                entry.holder = holder;
                entry.idleSince = null;
            }
        }
    }

    /** Starts the grace window; ignored if {@code holder} is not the holder. */
    public void detach(String sessionId, String holder)
    {
        synchronized (sessions)
        {
            Entry entry = sessions.get(sessionId);
            if (entry != null && holder.equals(entry.holder))
            {
                entry.holder = null;
                entry.idleSince = clock.instant();
            }
        }
    }

    /** Discards a session now, ignoring its grace window. */
    public void remove(String sessionId)
    {
        synchronized (sessions)
        {
            sessions.remove(sessionId);
        }
    }

    /** How many sessions are held, including those in their grace window. */
    public int size()
    {
        synchronized (sessions)
        {
            sweep();
            return sessions.size();
        }
    }

    /** Discards every session whose grace window has closed. */
    private void sweep()
    {
        Instant now = clock.instant();
        List<String> expired = new ArrayList<>();

        sessions.forEach((sessionId, entry) ->
        {
            if (entry.idleSince != null && !entry.idleSince.plus(grace).isAfter(now))
            {
                expired.add(sessionId);
            }
        });

        expired.forEach(sessions::remove);
    }

    /** {@code idleSince} is {@code null} while a connection holds the session. */
    private static final class Entry
    {
        private StudioSession session;
        private String holder;
        private Instant idleSince;

        private Entry(StudioSession session, String holder)
        {
            this.session = session;
            this.holder = holder;
        }

        private StudioSession session()
        {
            return session;
        }
    }
}
