package com.replaymodmcp.fabric;

import com.replaymodmcp.bridge.ClientRuntime;
import com.replaymodmcp.core.AddonBootstrap;
import net.fabricmc.api.ClientModInitializer;

import java.lang.reflect.InvocationHandler;
import java.lang.reflect.Method;
import java.lang.reflect.Proxy;

public class ReplayModMcpFabric implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        AddonBootstrap.start("fabric");
        registerTick("net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents", "END_CLIENT_TICK",
                "net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents$EndTick",
                new Runnable() {
                    @Override
                    public void run() {
                        ClientRuntime.onClientTick();
                    }
                });
        registerTick("net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents", "END",
                "net.fabricmc.fabric.api.client.rendering.v1.WorldRenderEvents$End",
                new Runnable() {
                    @Override
                    public void run() {
                        ClientRuntime.onRenderFrame();
                    }
                });
        registerTick("net.fabricmc.fabric.api.event.client.ClientTickCallback", "EVENT",
                "net.fabricmc.fabric.api.event.client.ClientTickCallback",
                new Runnable() {
                    @Override
                    public void run() {
                        ClientRuntime.onClientTick();
                    }
                });
    }

    private static void registerTick(String owner, String field, String listenerType, final Runnable callback) {
        try {
            Class<?> ownerClass = Class.forName(owner);
            Object event = ownerClass.getField(field).get(null);
            Class<?> listener = Class.forName(listenerType);
            Object proxy = Proxy.newProxyInstance(listener.getClassLoader(), new Class<?>[] {listener}, new InvocationHandler() {
                @Override
                public Object invoke(Object proxy, Method method, Object[] args) {
                    if ("equals".equals(method.getName())) {
                        return Boolean.valueOf(proxy == args[0]);
                    }
                    if ("hashCode".equals(method.getName())) {
                        return Integer.valueOf(System.identityHashCode(proxy));
                    }
                    if ("toString".equals(method.getName())) {
                        return "ReplayModMcpFabricListener";
                    }
                    callback.run();
                    return null;
                }
            });
            for (Method method : event.getClass().getMethods()) {
                if ("register".equals(method.getName()) && method.getParameterTypes().length == 1) {
                    method.invoke(event, proxy);
                    return;
                }
            }
        } catch (Throwable ignored) {
        }
    }
}
