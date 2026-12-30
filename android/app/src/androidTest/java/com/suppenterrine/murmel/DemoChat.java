package com.suppenterrine.murmel;

import android.app.Activity;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Ein erfundener Chat für die Store-Bilder. Für Murmel ist das eine fremde App.
 * Java, weil das Test-APK in seinem eigenen Prozess keine Kotlin-Bibliothek hat.
 */
public class DemoChat extends Activity {
    @Override
    protected void onCreate(Bundle state) {
        super.onCreate(state);
        LinearLayout page = new LinearLayout(this);
        page.setOrientation(LinearLayout.VERTICAL);
        page.setBackgroundColor(0xFFE9EEF2);
        page.setOnApplyWindowInsetsListener((view, insets) -> {
            android.graphics.Insets bars = insets.getInsets(WindowInsets.Type.systemBars());
            view.setPadding(0, bars.top, 0, bars.bottom);
            return insets;
        });

        TextView name = text("Lena", 20, 0xFF1D2B36);
        name.setTypeface(null, android.graphics.Typeface.BOLD);
        name.setBackgroundColor(Color.WHITE);
        name.setPadding(dp(20), dp(16), dp(20), dp(16));
        page.addView(name, new LinearLayout.LayoutParams(-1, -2));

        LinearLayout messages = new LinearLayout(this);
        messages.setOrientation(LinearLayout.VERTICAL);
        messages.setPadding(dp(14), dp(18), dp(14), dp(14));
        bubble(messages, "Wie war das Grillfest?", false);
        bubble(messages, "Sehr schön! Du hast gefehlt.", true);
        bubble(messages, "Ist noch eine Bratwurst für mich da?", false);
        bubble(messages, "Leider nein, die letzte ist gerade weg.", true);
        bubble(messages, "Oh nein. Das ist das Ende.", false);
        page.addView(messages, new LinearLayout.LayoutParams(-1, 0, 1));

        EditText field = new EditText(this);
        field.setHint("Nachricht");
        field.setTextSize(17);
        field.setTextColor(0xFF1D2B36);
        field.setHintTextColor(0xFF8A98A3);
        field.setBackground(shape(Color.WHITE, 26));
        field.setPadding(dp(20), dp(14), dp(20), dp(14));
        field.setMinLines(1);
        field.setSingleLine(false);
        // Die Tastatur könnte gelernte Wörter des Besitzers zeigen.
        field.setShowSoftInputOnFocus(false);
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-1, -2);
        place.setMargins(dp(12), dp(6), dp(12), dp(14));
        page.addView(field, place);
        setContentView(page);
        field.requestFocus();
    }

    private void bubble(LinearLayout into, String message, boolean mine) {
        TextView view = text(message, 17, 0xFF1D2B36);
        view.setBackground(shape(mine ? 0xFFCFE6DA : Color.WHITE, 18));
        view.setPadding(dp(16), dp(11), dp(16), dp(11));
        view.setMaxWidth(dp(290));
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(-2, -2);
        place.gravity = mine ? Gravity.END : Gravity.START;
        place.bottomMargin = dp(10);
        into.addView(view, place);
    }

    private TextView text(String value, int size, int color) {
        TextView view = new TextView(this);
        view.setText(value);
        view.setTextSize(size);
        view.setTextColor(color);
        view.setTextAlignment(View.TEXT_ALIGNMENT_VIEW_START);
        return view;
    }

    private GradientDrawable shape(int color, int radius) {
        GradientDrawable shape = new GradientDrawable();
        shape.setColor(color);
        shape.setCornerRadius(dp(radius));
        return shape;
    }

    private int dp(int value) {
        return Math.round(value * getResources().getDisplayMetrics().density);
    }
}
