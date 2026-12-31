package com.zhaijinye.gamepadstudio;

import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Color;
import android.os.Build;
import android.os.Bundle;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.View;
import android.view.WindowManager;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.FrameLayout;
import android.widget.LinearLayout;

public class MainActivity extends Activity implements AppView.Host {

    private AppView appView;
    private AlertDialog textDialog;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON);
        getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_ADJUST_RESIZE);

        appView = new AppView(this);
        FrameLayout root = new FrameLayout(this);
        root.addView(appView, new FrameLayout.LayoutParams(
                FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT));
        setContentView(root);
        hideSystemBars();
        appView.requestFocus();
    }

    @Override
    public void onWindowFocusChanged(boolean hasFocus) {
        super.onWindowFocusChanged(hasFocus);
        if (hasFocus) hideSystemBars();
    }

    private void hideSystemBars() {
        View decor = getWindow().getDecorView();
        decor.setSystemUiVisibility(
                View.SYSTEM_UI_FLAG_LAYOUT_STABLE
                        | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_FULLSCREEN
                        | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION
                        | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY);
    }

    @Override
    public boolean dispatchKeyEvent(KeyEvent event) {
        if (appView != null && appView.handleKey(event)) return true;
        return super.dispatchKeyEvent(event);
    }

    @Override
    public boolean dispatchGenericMotionEvent(MotionEvent event) {
        if (appView != null && appView.handleMotion(event)) return true;
        return super.dispatchGenericMotionEvent(event);
    }

    @Override
    protected void onResume() {
        super.onResume();
        if (appView != null) appView.onResume();
    }

    @Override
    protected void onPause() {
        super.onPause();
        if (appView != null) appView.onPause();
    }

    @Override
    public void onBackPressed() {
        if (textDialog != null && textDialog.isShowing()) {
            textDialog.dismiss();
            textDialog = null;
            return;
        }
        if (appView != null && appView.handleBack()) return;
        super.onBackPressed();
    }

    // ------------------------------------------------------------------ 文本输入
    @Override
    public void askText(String label, String hint, String initial, int maxLen, boolean multiline,
                        AppView.TextResult cb) {
        if (textDialog != null && textDialog.isShowing()) textDialog.dismiss();

        EditText input = new EditText(this);
        input.setText(initial == null ? "" : initial);
        input.setHint(hint == null ? "" : hint);
        input.setTextColor(Color.parseColor("#E6EDF3"));
        input.setHintTextColor(Color.parseColor("#6E7B8A"));
        input.setBackgroundColor(Color.parseColor("#161B22"));
        input.setPadding(dp(12), dp(10), dp(12), dp(10));
        if (maxLen > 0) {
            android.text.InputFilter[] filters = {
                    new android.text.InputFilter.LengthFilter(maxLen)
            };
            input.setFilters(filters);
        }
        if (multiline) {
            input.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE);
            input.setMinLines(4);
            input.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        } else {
            input.setInputType(InputType.TYPE_CLASS_TEXT);
            input.setSingleLine(true);
            input.setImeOptions(EditorInfo.IME_ACTION_DONE);
        }
        input.setSelection(input.getText().length());

        LinearLayout box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(10), dp(14), dp(4));
        box.addView(input, new LinearLayout.LayoutParams(
                LinearLayout.LayoutParams.MATCH_PARENT, LinearLayout.LayoutParams.WRAP_CONTENT));

        AlertDialog.Builder builder = new AlertDialog.Builder(this, android.R.style.Theme_Material_Dialog_NoActionBar)
                .setTitle(label == null ? "输入" : label)
                .setView(box)
                .setPositiveButton("确定", (d, w) -> {
                    String text = input.getText().toString();
                    textDialog = null;
                    cb.onText(text);
                })
                .setNegativeButton("取消", (d, w) -> textDialog = null);
        textDialog = builder.create();
        textDialog.setOnShowListener(d -> {
            textDialog.getButton(AlertDialog.BUTTON_POSITIVE).setTextColor(Color.parseColor("#2EE59D"));
            textDialog.getButton(AlertDialog.BUTTON_NEGATIVE).setTextColor(Color.parseColor("#9AA7B4"));
            input.requestFocus();
            android.view.inputmethod.InputMethodManager imm =
                    (android.view.inputmethod.InputMethodManager) getSystemService(INPUT_METHOD_SERVICE);
            if (imm != null) imm.showSoftInput(input, android.view.inputmethod.InputMethodManager.SHOW_IMPLICIT);
        });
        textDialog.show();
    }

    private int dp(int v) {
        return (int) (v * getResources().getDisplayMetrics().density);
    }
}
