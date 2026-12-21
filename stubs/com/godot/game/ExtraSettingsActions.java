package com.godot.game;

public interface ExtraSettingsActions {
    void launchGame();
    void refreshCurrentScreen();
    void requestImportMod();
    void runAsyncOperation(String title, ExtraSettingsRepository.ThrowingSupplier<String> op);
    void showMessage(String message);
    void showError(Exception error);
}
