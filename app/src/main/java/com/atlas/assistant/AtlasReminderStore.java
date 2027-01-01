package com.atlas.assistant;

import android.content.Context;
import android.content.SharedPreferences;
import java.util.ArrayList;
import org.json.JSONException;
import org.json.JSONObject;

final class AtlasReminderStore {
    static final class Reminder {
        final int id;
        final long triggerAt;
        final String ciphertext;
        final String iv;

        Reminder(int id, long triggerAt, String ciphertext, String iv) {
            this.id = id;
            this.triggerAt = triggerAt;
            this.ciphertext = ciphertext;
            this.iv = iv;
        }
    }

    private static final String PREFERENCES = "atlas_reminders";

    private AtlasReminderStore() {}

    static boolean save(Context context, int id, long triggerAt, String ciphertext, String iv) {
        try {
            JSONObject reminder = new JSONObject();
            reminder.put("trigger_at", triggerAt);
            reminder.put("ciphertext", ciphertext);
            reminder.put("iv", iv);
            return preferences(context).edit().putString(Integer.toString(id), reminder.toString())
                .commit();
        } catch (JSONException e) {
            return false;
        }
    }

    static ArrayList<Reminder> getUpcoming(Context context) {
        ArrayList<Reminder> reminders = new ArrayList<>();
        for (String idText : preferences(context).getAll().keySet()) {
            try {
                int id = Integer.parseInt(idText);
                JSONObject value = new JSONObject(preferences(context).getString(idText, ""));
                String ciphertext = value.getString("ciphertext");
                String iv = value.getString("iv");
                reminders.add(new Reminder(id, value.getLong("trigger_at"), ciphertext, iv));
            } catch (JSONException | NumberFormatException e) {
                preferences(context).edit().remove(idText).apply();
            }
        }
        return reminders;
    }

    static void remove(Context context, int id) {
        preferences(context).edit().remove(Integer.toString(id)).apply();
    }

    private static SharedPreferences preferences(Context context) {
        return context.getSharedPreferences(PREFERENCES, Context.MODE_PRIVATE);
    }
}
