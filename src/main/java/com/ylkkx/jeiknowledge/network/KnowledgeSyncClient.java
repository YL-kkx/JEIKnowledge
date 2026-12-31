package com.ylkkx.jeiknowledge.network;

import com.ylkkx.jeiknowledge.JeiAdvancement;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class KnowledgeSyncClient {

    private static final Map<Integer, String> ID_TO_UID = new HashMap<>();

    private static int sessionId = -1;
    private static int expectedIndex = 0;
    private static int expectedTotal = 0;
    private static final List<Integer> PENDING_IDS = new ArrayList<>();

    private KnowledgeSyncClient() {
    }

    public static synchronized void onDictionary(int session, int total, int index,
                                                 int[] ids, String[] uids, boolean last) {
        if (ids == null || uids == null) {
            return;
        }
        for (int i = 0; i < ids.length && i < uids.length; i++) {
            if (uids[i] != null) {
                ID_TO_UID.put(ids[i], uids[i]);
            }
        }
    }

    public static synchronized void onSnapshot(int session, int total, int index,
                                               int count, byte[] payload, boolean last) {
        if (index == 0) {

            sessionId = session;
            expectedIndex = 0;
            expectedTotal = total;
            PENDING_IDS.clear();
        }
        if (session != sessionId) {
            JeiAdvancement.LOGGER.debug(
                    "[JEI Advancement] Dropped stale snapshot chunk (session {} != {}).", session, sessionId);
            return;
        }
        if (index != expectedIndex) {
            JeiAdvancement.LOGGER.warn(
                    "[JEI Advancement] Snapshot chunk out of order: got {}, expected {}; "
                            + "aborting session (client will be resynced on next login/clone).",
                    index, expectedIndex);
            resetSession();
            return;
        }
        expectedIndex++;

        int[] ids;
        try {
            ids = IdCodec.decodeDelta(payload, count);
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.error("[JEI Advancement] Bad snapshot payload; aborting session.", t);
            resetSession();
            return;
        }
        for (int id : ids) {
            PENDING_IDS.add(id);
        }

        if (!last) {
            return;
        }
        if (expectedTotal != PENDING_IDS.size()) {
            JeiAdvancement.LOGGER.warn("[JEI Advancement] Snapshot incomplete: {} of {} id(s); "
                            + "applying what arrived.", PENDING_IDS.size(), expectedTotal);
        }
        List<Integer> snapshot = new ArrayList<>(PENDING_IDS);
        resetSession();
        applyFull(snapshot);
    }

    public static synchronized void onDelta(int count, byte[] payload,
                                            int[] pairIds, String[] pairUids) {
        if (pairIds != null && pairUids != null) {
            for (int i = 0; i < pairIds.length && i < pairUids.length; i++) {
                if (pairUids[i] != null) {
                    ID_TO_UID.put(pairIds[i], pairUids[i]);
                }
            }
        }
        int[] ids;
        try {
            ids = IdCodec.decodeDelta(payload, count);
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.error("[JEI Advancement] Bad delta payload, ignored.", t);
            return;
        }
        Set<String> uids = new LinkedHashSet<>();
        for (int id : ids) {
            String uid = ID_TO_UID.get(id);
            if (uid != null) {
                uids.add(uid);
            }
        }
        if (uids.isEmpty()) {
            return;
        }
        try {
            com.ylkkx.jeiknowledge.client.ClientPacketBridge.applyDelta(uids);
        } catch (Throwable t) {

            JeiAdvancement.LOGGER.debug("[JEI Advancement] Dropped knowledge delta: {}", t.toString());
        }
    }

    private static void applyFull(List<Integer> ids) {
        Set<String> uids = new LinkedHashSet<>(Math.max(16, ids.size()));
        int unknown = 0;
        for (Integer id : ids) {
            String uid = ID_TO_UID.get(id);
            if (uid == null) {
                unknown++;
                continue;
            }
            uids.add(uid);
        }
        if (unknown > 0) {
            JeiAdvancement.LOGGER.warn("[JEI Advancement] {} synced id(s) have no uid on the client "
                    + "(dictionary packet lost?); they are skipped.", unknown);
        }
        try {
            com.ylkkx.jeiknowledge.client.ClientPacketBridge.applySync(uids);
        } catch (Throwable t) {
            JeiAdvancement.LOGGER.error("[JEI Advancement] Client knowledge sync failed.", t);
        }
    }

    private static void resetSession() {
        sessionId = -1;
        expectedIndex = 0;
        expectedTotal = 0;
        PENDING_IDS.clear();
    }

    public static synchronized void reset() {
        ID_TO_UID.clear();
        resetSession();
    }
}
