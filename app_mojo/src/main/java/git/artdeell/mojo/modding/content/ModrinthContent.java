package git.artdeell.mojo.modding.content;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import git.artdeell.mojo.JVersionList;
import git.artdeell.mojo.Tools;
import git.artdeell.mojo.instances.Instance;
import git.artdeell.mojo.modding.modpacks.api.ApiHandler;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** Minimal Modrinth client for single mods, resource packs and shader packs. */
public final class ModrinthContent {
    public static final String TYPE_MOD = "mod";
    public static final String TYPE_RESOURCE_PACK = "resourcepack";
    public static final String TYPE_SHADER = "shader";
    public static final int PAGE_SIZE = 30;

    private static final ApiHandler API = new ApiHandler("https://api.modrinth.com/v2");
    private static final Pattern MC_VERSION =
            Pattern.compile("(?<![\\d.])(1\\.\\d{1,2}(?:\\.\\d+)?|2\\d\\.\\d+(?:\\.\\d+)?)(?![\\d.])");

    private ModrinthContent() {}

    public static final class Hit {
        public String id;
        public String title;
        public String description;
        public String author;
        public String iconUrl;
    }

    public static final class Version {
        public String name;
        public String fileName;
        public String url;
        @Nullable public String sha1;
    }

    /** What the selected instance runs on, used to filter results. */
    public static final class Target {
        @Nullable public String mcVersion;
        @Nullable public String loader;

        public String describe() {
            StringBuilder sb = new StringBuilder();
            if (mcVersion != null) sb.append(mcVersion);
            if (loader != null) {
                if (sb.length() > 0) sb.append(' ');
                sb.append(Character.toUpperCase(loader.charAt(0))).append(loader.substring(1));
            }
            return sb.toString();
        }
    }

    @NonNull
    public static Target detectTarget(@NonNull Instance instance) {
        Target target = new Target();
        String id = instance.versionId;
        if (id == null) return target;
        String lower = id.toLowerCase(Locale.ROOT);
        if (lower.contains("neoforge")) target.loader = "neoforge";
        else if (lower.contains("fabric")) target.loader = "fabric";
        else if (lower.contains("quilt")) target.loader = "quilt";
        else if (lower.contains("forge")) target.loader = "forge";

        try {
            JVersionList.Version info = Tools.getVersionInfo(id, true);
            if (info != null) {
                String parent = info.inheritsFrom != null ? info.inheritsFrom : info.id;
                Matcher exact = MC_VERSION.matcher(parent == null ? "" : parent);
                if (exact.find()) target.mcVersion = exact.group(1);
            }
        } catch (Throwable ignored) {
            // Fall back to guessing from the version name below
        }
        if (target.mcVersion == null) {
            Matcher matcher = MC_VERSION.matcher(id);
            String last = null;
            while (matcher.find()) last = matcher.group(1);
            target.mcVersion = last;
        }
        return target;
    }

    /** @return the hits, or null when the request failed */
    @Nullable
    public static List<Hit> search(String projectType, String query, @Nullable String mcVersion,
                                   @Nullable String loader, int offset) {
        StringBuilder facets = new StringBuilder("[[\"project_type:").append(projectType).append("\"]");
        if (mcVersion != null) facets.append(",[\"versions:").append(mcVersion).append("\"]");
        if (loader != null && TYPE_MOD.equals(projectType)) facets.append(",[\"categories:").append(loader).append("\"]");
        facets.append("]");

        HashMap<String, Object> params = new HashMap<>();
        params.put("facets", facets.toString());
        params.put("query", query == null ? "" : query);
        params.put("limit", PAGE_SIZE);
        params.put("index", "relevance");
        params.put("offset", offset);

        JsonObject response = API.get("search", params, JsonObject.class);
        if (response == null) return null;
        JsonArray hits = response.getAsJsonArray("hits");
        if (hits == null) return null;

        List<Hit> result = new ArrayList<>(hits.size());
        for (JsonElement element : hits) {
            JsonObject object = element.getAsJsonObject();
            Hit hit = new Hit();
            hit.id = string(object, "project_id");
            hit.title = string(object, "title");
            hit.description = string(object, "description");
            hit.author = string(object, "author");
            hit.iconUrl = string(object, "icon_url");
            if (hit.id != null && hit.title != null) result.add(hit);
        }
        return result;
    }

    /** @return the versions, or null when the request failed */
    @Nullable
    public static List<Version> versions(String projectId, String projectType,
                                         @Nullable String mcVersion, @Nullable String loader) {
        HashMap<String, Object> params = new HashMap<>();
        if (mcVersion != null) params.put("game_versions", "[\"" + mcVersion + "\"]");
        if (loader != null && TYPE_MOD.equals(projectType)) params.put("loaders", "[\"" + loader + "\"]");

        JsonArray response = API.get("project/" + projectId + "/version", params, JsonArray.class);
        if (response == null) return null;

        List<Version> result = new ArrayList<>(response.size());
        for (JsonElement element : response) {
            JsonObject object = element.getAsJsonObject();
            JsonArray files = object.getAsJsonArray("files");
            if (files == null || files.size() == 0) continue;
            JsonObject file = files.get(0).getAsJsonObject();
            for (JsonElement candidate : files) {
                JsonObject candidateObject = candidate.getAsJsonObject();
                JsonElement primary = candidateObject.get("primary");
                if (primary != null && !primary.isJsonNull() && primary.getAsBoolean()) {
                    file = candidateObject;
                    break;
                }
            }
            Version version = new Version();
            version.url = string(file, "url");
            version.fileName = string(file, "filename");
            String name = string(object, "name");
            String number = string(object, "version_number");
            version.name = name != null ? name : number;
            if (version.name != null && number != null && !version.name.contains(number)) {
                version.name = version.name + " (" + number + ")";
            }
            JsonObject hashes = file.has("hashes") && file.get("hashes").isJsonObject()
                    ? file.getAsJsonObject("hashes") : null;
            version.sha1 = hashes != null ? string(hashes, "sha1") : null;
            if (version.url != null && version.fileName != null && version.name != null) result.add(version);
        }
        return result;
    }

    @Nullable
    private static String string(JsonObject object, String key) {
        JsonElement element = object.get(key);
        if (element == null || element.isJsonNull()) return null;
        return element.getAsString();
    }
}
