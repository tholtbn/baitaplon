package com.auction.client.view;

import java.net.URL;
import javafx.scene.Scene;
import javafx.scene.control.Dialog;

/** Áp file CSS chung, để hộp thoại cũng có cỡ chữ như các màn hình chính. */
public final class AppStyle {

    private static final String STYLESHEET = "/css/style.css";

    private AppStyle() {}

    static void apply(Scene scene) {
        URL css = AppStyle.class.getResource(STYLESHEET);
        if (css != null) {
            scene.getStylesheets().add(css.toExternalForm());
        }
    }

    /** Trả về chính hộp thoại để gọi nối tiếp, vd. {@code AppStyle.apply(alert).showAndWait()}. */
    public static <D extends Dialog<?>> D apply(D dialog) {
        URL css = AppStyle.class.getResource(STYLESHEET);
        if (css != null) {
            dialog.getDialogPane().getStylesheets().add(css.toExternalForm());
        }
        return dialog;
    }
}
