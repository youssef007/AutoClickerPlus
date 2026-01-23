package com.example.android.autoclick;

import android.content.Context;
import android.content.SharedPreferences;
import com.google.gson.Gson;
import com.google.gson.reflect.TypeToken;
import java.lang.reflect.Type;
import java.util.ArrayList;
import java.util.List;

public class ProfileManager {

    private static final String PREFS_NAME = "AutoClickerProfiles";
    private static final String KEY_PROFILES = "profiles_";
    private static final String KEY_PROFILE_NAMES = "profile_names";

    private final SharedPreferences prefs;
    private final Gson gson;

    public ProfileManager(Context context) {
        this.prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE);
        this.gson = new Gson();
    }

    public void saveProfile(String profileName, ClickProfile profile) {
        SharedPreferences.Editor editor = prefs.edit();
        String json = gson.toJson(profile);
        editor.putString(KEY_PROFILES + profileName, json);

        // ✅ FIX: Commit first, then update names list
        editor.commit();

        // Now update the names list after profile is saved
        updateProfileNamesList();
    }

    public ClickProfile loadProfile(String profileName) {
        String json = prefs.getString(KEY_PROFILES + profileName, null);
        return json != null ? gson.fromJson(json, ClickProfile.class) : null;
    }

    public List<String> getProfileNames() {
        String json = prefs.getString(KEY_PROFILE_NAMES, "[]");
        Type type = new TypeToken<List<String>>(){}.getType();
        List<String> names = gson.fromJson(json, type);

        // ✅ FIX: If list is empty but profiles exist, rebuild it
        if (names.isEmpty()) {
            rebuildProfileNamesList();
            json = prefs.getString(KEY_PROFILE_NAMES, "[]");
            names = gson.fromJson(json, type);
        }

        return names;
    }

    public void deleteProfile(String profileName) {
        SharedPreferences.Editor editor = prefs.edit();
        editor.remove(KEY_PROFILES + profileName);

        // ✅ FIX: Commit first, then update names list
        editor.commit();

        // Now update the names list after profile is deleted
        updateProfileNamesList();
    }

    // ✅ NEW: Update names list without editor parameter
    private void updateProfileNamesList() {
        List<String> names = new ArrayList<>();

        // Read all current profiles
        for (String key : prefs.getAll().keySet()) {
            if (key.startsWith(KEY_PROFILES)) {
                names.add(key.substring(KEY_PROFILES.length()));
            }
        }

        // Save the updated list
        SharedPreferences.Editor editor = prefs.edit();
        String json = gson.toJson(names);
        editor.putString(KEY_PROFILE_NAMES, json);
        editor.commit();
    }

    // ✅ NEW: Rebuild the names list if corrupted
    private void rebuildProfileNamesList() {
        updateProfileNamesList();
    }
}
