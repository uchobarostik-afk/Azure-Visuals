package dev.azure.visuals;

import java.io.InputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Quietly compares the build number with the one in the GitHub repository. */
final class Updater {
    /** Raise with every release. The repository copy of this file is compared with the installed one. */
    static final int BUILD = 15;
    private static final String SOURCE =
            "https://raw.githubusercontent.com/uchobarostik-afk/Azure-Visuals/main/src/main/java/dev/azure/visuals/Updater.java";
    static volatile int remote = -1;
    private static boolean told;

    static void check() {
        if (AzureVisuals.config != null && !AzureVisuals.config.updateCheck) return;
        Thread thread = new Thread(() -> {
            try {
                HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(8)).build();
                HttpRequest request = HttpRequest.newBuilder(URI.create(SOURCE)).timeout(Duration.ofSeconds(10)).GET().build();
                HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream in = response.body()) {
                    if (response.statusCode() != 200) return;
                    String text = new String(in.readNBytes(64 * 1024));
                    Matcher m = Pattern.compile("int BUILD\\s*=\\s*(\\d+)").matcher(text);
                    if (m.find()) remote = Integer.parseInt(m.group(1));
                }
            } catch (Exception ignored) {
            }
        }, "azurevisuals-update");
        thread.setDaemon(true);
        thread.start();
    }

    /** Called from the client tick; says it once per game start. */
    static void tick() {
        net.minecraft.client.MinecraftClient mc = net.minecraft.client.MinecraftClient.getInstance();
        if (mc.player == null || mc.world == null) return;
        if (!told && remote > BUILD) {
            told = true;
            Extras.notify("Є нова версія Azure Visuals (збірка " + remote + ")");
        }
    }
}
