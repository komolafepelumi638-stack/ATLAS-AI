package com.atlas.assistant;

import android.content.Intent;
import android.os.Bundle;
import android.service.voice.VoiceInteractionSession;

public final class AtlasVoiceInteractionSession extends VoiceInteractionSession {
    public AtlasVoiceInteractionSession(AtlasVoiceInteractionSessionService service) {
        super(service);
    }

    @Override
    public void onShow(Bundle args, int showFlags) {
        super.onShow(args, showFlags);
        Intent launch = new Intent(getContext(), VoiceActivationActivity.class);
        launch.addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP | Intent.FLAG_ACTIVITY_SINGLE_TOP);
        startAssistantActivity(launch);
        hide();
    }
}
