package com.ylkkx.jeiknowledge.knowledge;

import com.ylkkx.jeiknowledge.knowledge.focus.ItemFocus;
import com.ylkkx.jeiknowledge.knowledge.focus.ItemFocusContributors;
import com.ylkkx.jeiknowledge.uid.UidResolver;

import net.minecraft.item.ItemStack;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.Set;

public final class KnowledgeEntryFactory {

    private KnowledgeEntryFactory() {
    }

    public static KnowledgeEntry create(ItemStack stack, String displayName,
                                        String identityUid, Collection<String> extraUids) {
        if (stack == null || stack.isEmpty()) {
            return null;
        }
        String primary = identityUid != null && !identityUid.isEmpty()
                ? identityUid
                : UidResolver.itemUid(stack);
        if (primary == null || primary.isEmpty()) {
            return null;
        }
        Set<String> foci = collectFoci(stack, extraUids);
        return new KnowledgeEntry(primary, foci, primary, displayName, "");
    }

    public static Set<String> collectFoci(ItemStack stack, Collection<String> extraUids) {
        Set<String> foci = new LinkedHashSet<>();
        if (extraUids != null) {
            for (String uid : extraUids) {
                if (uid != null && !uid.isEmpty()) {
                    foci.add(uid);
                }
            }
        }
        if (stack != null && !stack.isEmpty()) {
            for (ItemFocus focus : ItemFocusContributors.contribute(stack)) {
                String uid = focus.getUid();
                if (uid != null && !uid.isEmpty()) {
                    foci.add(uid);
                }
            }
        }
        return foci;
    }
}
