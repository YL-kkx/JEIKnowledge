package com.ylkkx.jeiknowledge.client;

import mezz.jei.api.IModPlugin;
import mezz.jei.api.IModRegistry;
import mezz.jei.api.IJeiRuntime;
import mezz.jei.api.JEIPlugin;

@JEIPlugin
public class JeiPlugin implements IModPlugin {

    @Override
    public void register(IModRegistry registry) {

        KnowledgeClient.setIngredientRegistry(registry.getIngredientRegistry());
    }

    @Override
    public void onRuntimeAvailable(IJeiRuntime jeiRuntime) {
        KnowledgeClient.setRuntime(jeiRuntime);
    }
}
