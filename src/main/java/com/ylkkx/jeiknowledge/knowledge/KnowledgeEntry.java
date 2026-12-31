package com.ylkkx.jeiknowledge.knowledge;

import com.ylkkx.jeiknowledge.knowledge.focus.ItemFocusKind;
import com.ylkkx.jeiknowledge.uid.UidResolver;
import net.minecraft.item.ItemStack;

import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

public class KnowledgeEntry {

    private final String uid;

    private final Set<String> foci;

    private final String knowledgeId;

    private final String displayName;

    private final String description;

    public KnowledgeEntry(String uid, String knowledgeId,
                          String displayName, String description) {
        this(uid, Collections.<String>singleton(uid), knowledgeId, displayName, description);
    }

    public KnowledgeEntry(String uid, Collection<String> foci, String knowledgeId,
                          String displayName, String description) {
        this.uid = Objects.requireNonNull(uid, "uid must not be null");
        Set<String> all = new LinkedHashSet<>();
        if (foci != null) {
            for (String focus : foci) {
                if (focus != null && !focus.isEmpty()) {
                    all.add(focus);
                }
            }
        }
        all.add(uid);
        this.foci = Collections.unmodifiableSet(all);
        this.knowledgeId = knowledgeId == null ? uid : knowledgeId;
        this.displayName = displayName == null ? "" : displayName;
        this.description = description == null ? "" : description;
    }

    public static KnowledgeEntry forStack(ItemStack stack, String displayName, String description) {
        return forSpecialStack(stack, displayName, description, null);
    }

    public static KnowledgeEntry forSpecialStack(ItemStack stack, String displayName) {
        return forSpecialStack(stack, displayName, "", null);
    }

    public static KnowledgeEntry forSpecialStack(ItemStack stack, String displayName, String identityUid) {
        return forSpecialStack(stack, displayName, "", identityUid);
    }

    private static KnowledgeEntry forSpecialStack(ItemStack stack, String displayName,
                                                  String description, String identityUid) {

        return KnowledgeEntryFactory.create(stack, displayName, identityUid, null);
    }

    public static KnowledgeEntry forBucket(String bucketUid, String fluidUid, String displayName) {
        Set<String> foci = new LinkedHashSet<>();
        foci.add(bucketUid);
        if (fluidUid != null && !fluidUid.isEmpty()) {
            foci.add(fluidUid);
        }
        return new KnowledgeEntry(bucketUid, foci, bucketUid, displayName, "");
    }

    public static KnowledgeEntry forEnchantedBook(String bookUid,
                                                  Collection<String> enchantUids,
                                                  String displayName) {
        Set<String> foci = new LinkedHashSet<>();
        foci.add(bookUid);
        if (enchantUids != null) {
            foci.addAll(enchantUids);
        }
        return new KnowledgeEntry(bookUid, foci, bookUid, displayName, "");
    }

    public String getUid() {
        return uid;
    }

    public String getJeiEntryUid() {
        return uid;
    }

    public String getKnowledgeId() {
        return knowledgeId;
    }

    public String getDisplayName() {
        return displayName;
    }

    public String getDescription() {
        return description;
    }

    public Set<String> getFoci() {
        return foci;
    }

    public boolean matchesUid(String queryUid) {
        return queryUid != null && foci.contains(queryUid);
    }

    public Set<String> getFoci(ItemFocusKind kind) {
        if (kind == null) {
            return Collections.emptySet();
        }
        Set<String> slice = new LinkedHashSet<>();
        for (String focus : foci) {
            if (kind.matches(focus)) {
                slice.add(focus);
            }
        }
        return slice.isEmpty() ? Collections.<String>emptySet() : Collections.unmodifiableSet(slice);
    }

    public Set<ItemFocusKind> getKinds() {
        Set<ItemFocusKind> kinds = new LinkedHashSet<>();
        for (String focus : foci) {
            for (ItemFocusKind kind : ItemFocusKind.values()) {
                if (kind.matches(focus)) {
                    kinds.add(kind);
                }
            }
        }
        return kinds.isEmpty() ? Collections.<ItemFocusKind>emptySet() : Collections.unmodifiableSet(kinds);
    }

    public KnowledgeEntry withExtraFoci(Collection<String> extra) {
        if (extra == null || extra.isEmpty()) {
            return this;
        }
        Set<String> merged = new LinkedHashSet<>(foci);
        merged.addAll(extra);
        return new KnowledgeEntry(uid, merged, knowledgeId, displayName, description);
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof KnowledgeEntry)) {
            return false;
        }
        KnowledgeEntry that = (KnowledgeEntry) o;
        return uid.equals(that.uid) && knowledgeId.equals(that.knowledgeId);
    }

    @Override
    public int hashCode() {
        return Objects.hash(uid, knowledgeId);
    }

    @Override
    public String toString() {
        return "KnowledgeEntry{uid='" + uid + "', knowledgeId='" + knowledgeId
                + "', foci=" + foci + ", displayName='" + displayName + "'}";
    }
}
