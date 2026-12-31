package dev.azure.visuals;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.message.v1.ClientReceiveMessageEvents;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.hud.VanillaHudElements;
import net.fabricmc.fabric.api.event.player.AttackEntityCallback;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.util.InputUtil;
import net.minecraft.entity.LivingEntity;
import net.minecraft.util.ActionResult;
import net.minecraft.util.Identifier;
import org.lwjgl.glfw.GLFW;

import java.util.HashSet;
import java.util.Set;

public class AzureVisuals implements ClientModInitializer {
    private static boolean fpsAsked;
    public static Config config;
    public static final java.util.List<KeyBinding> KEYS = new java.util.ArrayList<>();
    /** Key each binding has when the mod registers it, used by the reset buttons. */
    static final java.util.Map<KeyBinding, Integer> KEY_DEFAULTS = new java.util.HashMap<>();
    public static final java.util.Map<KeyBinding, String> KEY_NAMES = new java.util.HashMap<>();
    public static KeyBinding menuKeyBinding, quickKeyBinding, pickupKeyBinding, recipeKeyBinding, freelookKeyBinding;

    /** Key code the binding is currently set to (or -1 when unbound). */
    public static int codeOf(KeyBinding binding) {
        if (binding == null) return -1;
        try {
            return InputUtil.fromTranslationKey(binding.getBoundKeyTranslationKey()).getCode();
        } catch (Exception e) {
            return -1;
        }
    }

    private final Set<Integer> heldKeys = new HashSet<>();
    private int commandCooldown;

    /** A command typed in the wrong keyboard layout is turned back into English before it is sent. */
    private static void registerLayoutFix() {
        net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents.MODIFY_COMMAND.register(command -> {
            String fixed = fixLayout(command);
            return fixed == null ? command : fixed;
        });
        // "/" typed on a Ukrainian layout comes out as ".", so the game thinks it is a chat message
        net.fabricmc.fabric.api.client.message.v1.ClientSendMessageEvents.ALLOW_CHAT.register(message -> {
            if (!message.startsWith(".")) return true;
            String fixed = fixLayout(message.substring(1));
            if (fixed == null) return true;
            net.minecraft.client.MinecraftClient.getInstance().player.networkHandler.sendChatCommand(fixed);
            return false;
        });
    }

    private static String fixLayout(String command) {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (config == null || !config.layoutFix || mc.player == null) return null;
        var root = mc.player.networkHandler.getCommandDispatcher().getRoot();
        return LayoutFix.fix(command, name -> root.getChild(name) != null);
    }

    @Override
    public void onInitializeClient() {
        config = Config.load();
        Backup.run();

        KeyBinding.Category category = KeyBinding.Category.create(Identifier.of("azurevisuals", "main"));
        KeyBinding menuKey = key("menu", GLFW.GLFW_KEY_RIGHT_SHIFT, category);
        KeyBinding waypointKey = key("waypoint", GLFW.GLFW_KEY_B, category);
        KeyBinding friendKey = key("friend", GLFW.GLFW_KEY_G, category);
        KeyBinding zoomKey = key("zoom", GLFW.GLFW_KEY_C, category);
        KeyBinding acceptKey = key("accept", GLFW.GLFW_KEY_N, category);
        KeyBinding stopwatchKey = key("stopwatch", GLFW.GLFW_KEY_K, category);
        KeyBinding copyKey = key("copy", GLFW.GLFW_KEY_J, category);
        KeyBinding hideKey = key("hide", GLFW.GLFW_KEY_O, category);
        KeyBinding chatKey = key("chatlog", GLFW.GLFW_KEY_Y, category);
        KeyBinding mapKey = key("fullmap", GLFW.GLFW_KEY_M, category);
        KeyBinding layoutKey = key("layout", GLFW.GLFW_KEY_L, category);
        KeyBinding portalKey = key("portal", GLFW.GLFW_KEY_V, category);
        KeyBinding quickKey = key("quick", GLFW.GLFW_KEY_RIGHT_CONTROL, category);
        pickupKeyBinding = key("pickup", GLFW.GLFW_KEY_P, category);
        recipeKeyBinding = key("recipe", GLFW.GLFW_KEY_U, category);
        freelookKeyBinding = key("freelook", GLFW.GLFW_KEY_LEFT_ALT, category);
        menuKeyBinding = menuKey;
        quickKeyBinding = quickKey;
        Tweaks.registerInventoryAnimation();
        RecipeHints.register();
        Capes.refresh();
        net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents.CLIENT_STOPPING.register(Comfort::restore);
        Updater.check();
        net.fabricmc.fabric.api.client.screen.v1.ScreenEvents.AFTER_INIT.register((client, screen, w, h) -> {
            if (screen instanceof net.minecraft.client.gui.screen.TitleScreen && !fpsAsked && config.fpsPrompt
                    && FpsModsScreen.anyMissing()) {
                fpsAsked = true;
                client.execute(() -> client.setScreen(new FpsModsScreen(screen)));
            }
        });

        registerLayoutFix();

        ClientTickEvents.END_CLIENT_TICK.register(client -> {
            while (menuKey.wasPressed()) client.setScreen(new MenuScreen());
            while (waypointKey.wasPressed()) {
                if (client.player != null) {
                    Waypoints.add(client, "", client.player.getBlockX(), client.player.getBlockY(), client.player.getBlockZ());
                }
            }
            while (friendKey.wasPressed()) Waypoints.toggleFriend(client);
            runBinds(client);
            while (acceptKey.wasPressed()) Sharing.accept();
            Minimap.tick(client);
            while (stopwatchKey.wasPressed()) Info.toggleStopwatch();
            while (copyKey.wasPressed()) Info.copyCoords(client);
            while (hideKey.wasPressed()) Hud.hidden = !Hud.hidden;
            while (chatKey.wasPressed()) client.setScreen(new ChatLogScreen());
            while (quickKey.wasPressed()) {
                if (client.currentScreen == null) client.setScreen(new QuickScreen());
            }
            More.tick(client);
            while (mapKey.wasPressed()) {
                if (client.currentScreen == null && client.player != null) client.setScreen(new FullMapScreen());
            }
            while (portalKey.wasPressed()) More.portal(client);
            while (layoutKey.wasPressed()) {
                for (int i = 1; i <= 3; i++) {
                    String slot = String.valueOf((config.layoutSlot + i - 1) % 3 + 1);
                    if (config.layouts.containsKey(slot)) {
                        config.layoutSlot = Integer.parseInt(slot);
                        config.loadLayout(slot);
                        Extras.notify("Розкладка " + slot);
                        break;
                    }
                }
            }
            DamageNumbers.tick();
            Tweaks.tick(client);
            Info.tick(client);
            Navigation.tick(client);
            Extras.zooming = config.zoom && client.currentScreen == null && zoomKey.isPressed();
            Extras.tick(client);
            Effects.tick(client);
            Hud.tick(client);
            Features.tick(client);
        });

        net.fabricmc.fabric.api.client.item.v1.ItemTooltipCallback.EVENT.register((stack, tooltipContext, tooltipType, lines) -> Tooltips.add(stack, lines));
        ClientReceiveMessageEvents.GAME.register((message, overlay) -> {
            if (!overlay) {
                Sharing.receive(message.getString());
                ChatLog.add(message.getString());
                EventCoords.parse(message.getString());
            }
        });
        ClientReceiveMessageEvents.CHAT.register((message, signed, sender, params, time) ->
{
                    Sharing.receive(message.getString());
                    ChatLog.add(message.getString());
                });

        AttackEntityCallback.EVENT.register((player, world, hand, entity, hit) -> {
            if (Pets.isPet(entity)) return ActionResult.FAIL;
            if (world.isClient() && entity instanceof LivingEntity living && !living.isInvisible()) {
                Hud.setTarget(living);
                DamageNumbers.track(living);
                Extras.hit();
                More.attacked(living);
                HitParticles.hit(living);
            }
            return ActionResult.PASS;
        });

        HudElementRegistry.addLast(Identifier.of("azurevisuals", "hud"),
                (context, tickCounter) -> Hud.render(context));

        HudElementRegistry.replaceElement(VanillaHudElements.CROSSHAIR, original -> (context, tickCounter) -> {
            if (config.crosshair) Hud.crosshair(context);
            else original.render(context, tickCounter);
        });
    }

    private static KeyBinding key(String name, int code, KeyBinding.Category category) {
        KeyBinding binding = KeyBindingHelper.registerKeyBinding(
                new KeyBinding("key.azurevisuals." + name, InputUtil.Type.KEYSYM, code, category));
        KEYS.add(binding);
        KEY_NAMES.put(binding, "key.azurevisuals." + name);
        KEY_DEFAULTS.put(binding, code);
        return binding;
    }

    private void runBinds(MinecraftClient mc) {
        if (commandCooldown > 0) commandCooldown--;
        if (mc.player == null) return;
        for (Config.Bind bind : config.binds) {
            boolean down = InputUtil.isKeyPressed(mc.getWindow(), bind.key);
            if (!down) {
                heldKeys.remove(bind.key);
                continue;
            }
            // one press sends one command
            if (!heldKeys.add(bind.key)) continue;
            if (!config.bindsEnabled || mc.currentScreen != null || commandCooldown > 0) continue;
            if (bind.command.startsWith("/")) mc.player.networkHandler.sendChatCommand(bind.command.substring(1));
            else mc.player.networkHandler.sendChatMessage(bind.command);
            commandCooldown = 20;
        }
    }
}
