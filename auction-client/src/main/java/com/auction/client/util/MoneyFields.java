package com.auction.client.util;

import com.auction.client.model.MoneyInput;
import java.util.Optional;
import javafx.scene.control.TextField;
import javafx.scene.control.TextFormatter;

/** Gắn quy tắc {@link MoneyInput} vào ô nhập của JavaFX. */
public final class MoneyFields {

    private MoneyFields() {}

    public static void install(TextField... fields) {
        for (TextField field : fields) {
            field.setTextFormatter(new TextFormatter<>(MoneyFields::onChange));
        }
    }

    /** Chạy trước mỗi lần nội dung ô đổi; trả null nghĩa là từ chối lần gõ đó. */
    private static TextFormatter.Change onChange(TextFormatter.Change change) {
        if (!change.isContentChange()) {
            return change; // chỉ di chuyển con trỏ hoặc bôi đen
        }
        String typed = change.getControlNewText();
        Optional<String> formatted = MoneyInput.reformat(typed);
        if (formatted.isEmpty()) {
            return null;
        }
        int caret = caretPosition(change, typed, formatted.get());
        change.setRange(0, change.getControlText().length());
        change.setText(formatted.get());
        change.setCaretPosition(caret);
        change.setAnchor(caret);
        return change;
    }

    private static int caretPosition(TextFormatter.Change change, String typed, String formatted) {
        int caret = change.getCaretPosition();
        int position = MoneyInput.caretAfter(
                formatted, MoneyInput.significantLength(typed.substring(0, caret)));
        // Phím Delete ngay trước dấu phẩy: bước qua dấu phẩy, nếu không con trỏ sẽ đứng yên mãi.
        boolean forwardDelete = change.getText().isEmpty()
                && change.getRangeStart() == change.getControlCaretPosition();
        boolean beforeComma = position < formatted.length() && formatted.charAt(position) == ',';
        return forwardDelete && beforeComma ? position + 1 : position;
    }
}
