package com.ylkkx.jeiknowledge.knowledge;

import com.ylkkx.jeiknowledge.knowledge.focus.ItemFocusKind;
import com.ylkkx.jeiknowledge.uid.UidResolver;
import net.minecraft.item.ItemStack;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

public final class KnowledgeRegistry {

    private static final Logger LOGGER = LogManager.getLogger("JEI Advancement Knowledge");

    private static final String LEGACY_PREFIX = "heiadv:";

    private static final Map<String, KnowledgeEntry> BY_UID = new ConcurrentHashMap<>();

    private static final Map<String, KnowledgeEntry> BY_FOCUS = new ConcurrentHashMap<>();

    private static final Map<String, KnowledgeEntry> BY_KNOWLEDGE_ID = new ConcurrentHashMap<>();

    private KnowledgeRegistry() {
    }

    public static KnowledgeEntry register(KnowledgeEntry entry) {
        if (entry == null) {
            return null;
        }
        synchronized (KnowledgeRegistry.class) {

            if (UidResolver.isAuxiliaryUid(entry.getUid())) {
                LOGGER.warn("[JEI Advancement][MAP] Knowledge entry '{}' uses an auxiliary uid as identity; "
                                + "it has no matching JEI item entry.",
                        entry.getUid());
            }
            KnowledgeEntry existing = BY_KNOWLEDGE_ID.get(entry.getKnowledgeId());
            if (existing == null) {

                KnowledgeEntry byUid = BY_UID.get(entry.getUid());
                if (byUid != null) {
                    existing = byUid;
                }
            }
            if (existing != null && !existing.getFoci().containsAll(entry.getFoci())) {

                entry = existing.withExtraFoci(entry.getFoci());
            } else if (existing != null) {
                entry = existing;
            }
            unindex(existing);
            BY_UID.put(entry.getUid(), entry);
            BY_KNOWLEDGE_ID.put(entry.getKnowledgeId(), entry);
            for (String focus : entry.getFoci()) {
                KnowledgeEntry other = BY_FOCUS.get(focus);
                if (other != null && !other.getKnowledgeId().equals(entry.getKnowledgeId())) {
                    LOGGER.warn("[JEI Advancement][MAP] Focus collision: '{}' claimed by both '{}' and '{}'",
                            focus, other.getKnowledgeId(), entry.getKnowledgeId());
                }
                BY_FOCUS.put(focus, entry);
            }
            return entry;
        }
    }

    public static KnowledgeEntry registerStack(ItemStack stack, Collection<String> extraJeiUids) {
        return registerStack(stack, extraJeiUids, null);
    }

    public static KnowledgeEntry registerStack(ItemStack stack, Collection<String> extraJeiUids,
                                               String identityUid) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        String identity = sanitizeUid(identityUid);

        Set<String> extra = null;
        if (extraJeiUids != null && !extraJeiUids.isEmpty()) {
            extra = new LinkedHashSet<>();
            for (String uid : extraJeiUids) {
                String sane = sanitizeUid(uid);
                if (sane != null) {
                    extra.add(sane);
                }
            }
        }

        KnowledgeEntry base = KnowledgeEntryFactory.create(stack, stack.getDisplayName(),
                identity, extra);
        if (base == null) {
            return null;
        }
        return register(base);
    }

    private static void unindex(KnowledgeEntry entry) {
        if (entry == null) {
            return;
        }
        BY_UID.remove(entry.getUid());
        BY_KNOWLEDGE_ID.remove(entry.getKnowledgeId());
        for (String focus : entry.getFoci()) {
            KnowledgeEntry indexed = BY_FOCUS.get(focus);
            if (indexed != null && indexed.getKnowledgeId().equals(entry.getKnowledgeId())) {
                BY_FOCUS.remove(focus);
            }
        }
    }

    public static KnowledgeEntry getByUid(String uid) {
        return uid == null ? null : BY_UID.get(uid);
    }

    public static KnowledgeEntry getByFocus(String focusUid) {
        return focusUid == null ? null : BY_FOCUS.get(focusUid);
    }

    public static KnowledgeEntry getByKnowledgeId(String knowledgeId) {
        return knowledgeId == null ? null : BY_KNOWLEDGE_ID.get(knowledgeId);
    }

    public static Collection<KnowledgeEntry> getAllEntries() {
        return Collections.unmodifiableCollection(BY_KNOWLEDGE_ID.values());
    }

    public static Set<String> getAllUids() {
        return Collections.unmodifiableSet(BY_FOCUS.keySet());
    }

    public static boolean isRegistered(String uid) {
        return uid != null && (BY_FOCUS.containsKey(uid) || BY_UID.containsKey(uid));
    }

    public static int size() {
        return BY_KNOWLEDGE_ID.size();
    }

    public static String heiEntryUid(KnowledgeEntry entry) {
        return entry == null ? null : entry.getUid();
    }

    public static KnowledgeEntry getByJeiEntryUid(String heiEntryUid) {
        return getByUid(heiEntryUid);
    }

    public static Set<String> getJeiEntryUids() {
        return Collections.unmodifiableSet(BY_UID.keySet());
    }

    public static Set<String> getFocusUids(ItemFocusKind kind) {
        if (kind == null) {
            return Collections.emptySet();
        }
        Set<String> uids = new LinkedHashSet<>();
        for (String focus : BY_FOCUS.keySet()) {
            if (kind.matches(focus)) {
                uids.add(focus);
            }
        }
        return Collections.unmodifiableSet(uids);
    }

    public static Collection<KnowledgeEntry> getEntriesByKind(ItemFocusKind kind) {
        if (kind == null) {
            return Collections.emptyList();
        }
        List<KnowledgeEntry> entries = new ArrayList<>();
        for (KnowledgeEntry entry : BY_KNOWLEDGE_ID.values()) {
            if (!entry.getFoci(kind).isEmpty()) {
                entries.add(entry);
            }
        }
        return Collections.unmodifiableList(entries);
    }

    public static Map<ItemFocusKind, Integer> getDimensionCounts() {
        Map<ItemFocusKind, Integer> counts = new LinkedHashMap<>();
        for (ItemFocusKind kind : ItemFocusKind.values()) {
            counts.put(kind, getFocusUids(kind).size());
        }
        return Collections.unmodifiableMap(counts);
    }

    public static void clear() {
        synchronized (KnowledgeRegistry.class) {
            BY_UID.clear();
            BY_FOCUS.clear();
            BY_KNOWLEDGE_ID.clear();
        }
    }

    public static Set<String> expandAliases(Collection<String> uids) {
        Set<String> result = new LinkedHashSet<>();
        if (uids == null || uids.isEmpty()) {
            return result;
        }
        for (String raw : uids) {
            String uid = sanitizeUid(raw);
            if (uid == null) {
                continue;
            }
            result.add(uid);
            KnowledgeEntry entry = BY_FOCUS.get(uid);
            if (entry == null) {
                entry = BY_UID.get(uid);
            }
            if (entry != null && uid.equals(entry.getUid())) {

                result.addAll(entry.getFoci());
            }
        }
        return result;
    }

    public static String sanitizeUid(String uid) {
        if (uid == null || uid.isEmpty()) {
            return null;
        }
        if (!uid.startsWith(LEGACY_PREFIX)) {
            return uid;
        }
        String rest = uid.substring(LEGACY_PREFIX.length());
        if (rest.startsWith("item:")) {
            return nonEmpty(rest.substring("item:".length()));
        }
        if (rest.startsWith("block:")) {
            return nonEmpty(rest.substring("block:".length()));
        }
        if (rest.startsWith("item_fluid_bucket:")) {
            return nonEmpty(UidResolver.FLUID_PREFIX + rest.substring("item_fluid_bucket:".length()));
        }
        if (rest.startsWith("fluid:")) {
            return nonEmpty(UidResolver.FLUID_PREFIX + rest.substring("fluid:".length()));
        }
        if (rest.startsWith("enchanted_book:")) {
            return nonEmpty(rest.substring("enchanted_book:".length()));
        }
        return null;
    }

    private static String nonEmpty(String value) {
        return value == null || value.isEmpty() ? null : value;
    }
}
