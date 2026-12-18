package com.godot.game;

import android.content.Context;

public final class PayloadManager {
    public static final class Status {
        public boolean ready;
    }

    public PayloadManager(Context context) {}

    public Status getStatus() {
        return new Status();
    }
}
