package com.ylkkx.jeiknowledge.knowledge.focus;

import net.minecraft.item.ItemStack;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

public final class ItemFocusContributors {

    private static final Logger LOGGER = LogManager.getLogger("JEI Advancement Knowledge");

    private static final Object LOCK = new Object();

    private static final List<ItemFocusContributor> REGISTRY = new ArrayList<>();

    private static volatile List<ItemFocusContributor> SNAPSHOT = Collections.emptyList();

    static {
        registerBuiltins();
    }

    private ItemFocusContributors() {
    }

    public static void registerBuiltins() {
        register(new FluidContainerFocusContributor());
        register(new FluidBlockItemFocusContributor());
        register(new EnchantedBookFocusContributor());
        register(new SpawnEggFocusContributor());
    }

    public static boolean register(ItemFocusContributor contributor) {
        if (contributor == null || contributor.id() == null || contributor.id().isEmpty()) {
            LOGGER.warn("[JEI Advancement] Ignored focus contributor without id: {}", contributor);
            return false;
        }
        synchronized (LOCK) {
            for (ItemFocusContributor existing : REGISTRY) {
                if (existing.id().equals(contributor.id())) {
                    return false;
                }
            }
            REGISTRY.add(contributor);
            List<ItemFocusContributor> sorted = new ArrayList<>(REGISTRY);
            sorted.sort((a, b) -> Integer.compare(b.priority(), a.priority()));
            SNAPSHOT = Collections.unmodifiableList(sorted);
            return true;
        }
    }

    public static List<ItemFocusContributor> contributors() {
        return SNAPSHOT;
    }

    public static List<ItemFocus> contribute(ItemStack stack) {
        List<ItemFocus> foci = new ArrayList<>();
        if (stack == null || stack.isEmpty()) {
            return foci;
        }
        for (ItemFocusContributor contributor : SNAPSHOT) {
            try {
                if (!contributor.appliesTo(stack)) {
                    continue;
                }
                Collection<ItemFocus> contributed = contributor.contribute(stack);
                if (contributed == null || contributed.isEmpty()) {
                    continue;
                }
                for (ItemFocus focus : contributed) {
                    if (focus != null) {
                        foci.add(focus);
                    }
                }
            } catch (Throwable t) {
                LOGGER.debug("[JEI Advancement] Focus contributor '{}' failed for {}",
                        contributor.id(), stack, t);
            }
        }
        return foci;
    }

    public static Set<String> fallbackUids(ItemStack stack) {
        Set<String> uids = new LinkedHashSet<>();
        for (ItemFocus focus : contribute(stack)) {
            if (focus.getUid() != null && !focus.getUid().isEmpty()) {
                uids.add(focus.getUid());
            }
        }
        return uids;
    }

    public static Set<ItemFocusKind> kinds(ItemStack stack) {
        Set<ItemFocusKind> kinds = new LinkedHashSet<>();
        for (ItemFocus focus : contribute(stack)) {
            kinds.add(focus.getKind());
        }
        return kinds;
    }
}
