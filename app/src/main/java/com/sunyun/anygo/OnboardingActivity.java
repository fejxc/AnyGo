package com.sunyun.anygo;

import android.Manifest;
import android.annotation.SuppressLint;
import android.app.AlertDialog;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.os.Bundle;
import android.text.Spannable;
import android.text.SpannableStringBuilder;
import android.text.TextPaint;
import android.text.method.LinkMovementMethod;
import android.text.method.MovementMethod;
import android.text.style.ClickableSpan;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.Window;
import android.widget.Button;
import android.widget.CheckBox;
import android.widget.TextView;

import androidx.annotation.NonNull;
import androidx.appcompat.app.AppCompatActivity;
import androidx.preference.PreferenceManager;

import com.sunyun.anygo.utils.GoUtils;

import java.util.ArrayList;

/**
 * 首次启动协议与定位权限引导页：仅在未完成首次协议确认时由 MainActivity 跳转展示。
 */
public class OnboardingActivity extends AppCompatActivity {
    private static final String KEY_ACCEPT_AGREEMENT = "KEY_ACCEPT_AGREEMENT";
    private static final String KEY_ACCEPT_PRIVACY = "KEY_ACCEPT_PRIVACY";
    private static final String KEY_SKIP_WELCOME = "KEY_SKIP_WELCOME";

    private static final int SDK_PERMISSION_REQUEST = 127;

    private final ArrayList<String> mReqPermissions = new ArrayList<>();
    private SharedPreferences mPreferences;
    private boolean mIsPermission = false;
    private CheckBox checkBox;
    private boolean mAgreement;
    private boolean mPrivacy;

    /** 是否已完成首次协议流程（后续冷启动由 MainActivity 直接进入，不再经过引导页） */
    public static boolean isOnboardingCompleted(Context context) {
        SharedPreferences prefs = context.getSharedPreferences(KEY_ACCEPT_AGREEMENT, MODE_PRIVATE);
        return prefs.getBoolean(KEY_ACCEPT_AGREEMENT, false)
                && prefs.getBoolean(KEY_ACCEPT_PRIVACY, false)
                && prefs.getBoolean(KEY_SKIP_WELCOME, false);
    }

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);

        PreferenceManager.setDefaultValues(this, R.xml.preferences_main, false);

        mPreferences = getSharedPreferences(KEY_ACCEPT_AGREEMENT, MODE_PRIVATE);
        if (isOnboardingCompleted(this)) {
            goToMain();
            return;
        }

        setContentView(R.layout.activity_welcome);

        Button startBtn = findViewById(R.id.startButton);
        startBtn.setOnClickListener(v -> startMainActivity());

        checkAgreementAndPrivacy();
    }

    @Override
    public void onRequestPermissionsResult(int requestCode, @NonNull String[] permissions, @NonNull int[] grantResults) {
        if (requestCode == SDK_PERMISSION_REQUEST) {
            for (int i = 0; i < mReqPermissions.size() && i < grantResults.length; i++) {
                if (grantResults[i] != PackageManager.PERMISSION_GRANTED) {
                    GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_permission));
                    return;
                }
            }
            mIsPermission = !mReqPermissions.isEmpty() && grantResults.length >= mReqPermissions.size();
        }
        super.onRequestPermissionsResult(requestCode, permissions, grantResults);
    }

    private void checkDefaultPermissions() {
        mReqPermissions.clear();
        if (checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            mReqPermissions.add(Manifest.permission.ACCESS_FINE_LOCATION);
        }
        if (checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION) != PackageManager.PERMISSION_GRANTED) {
            mReqPermissions.add(Manifest.permission.ACCESS_COARSE_LOCATION);
        }

        if (mReqPermissions.isEmpty()) {
            mIsPermission = true;
        } else {
            requestPermissions(mReqPermissions.toArray(new String[0]), SDK_PERMISSION_REQUEST);
        }
    }

    private void startMainActivity() {
        if (!checkBox.isChecked()) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_agreement));
            return;
        }

        if (!GoUtils.isNetworkAvailable(this)) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_network));
            return;
        }

        if (!GoUtils.isGpsOpened(this)) {
            GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_gps));
            return;
        }

        if (mIsPermission) {
            mPreferences.edit().putBoolean(KEY_SKIP_WELCOME, true).apply();
            goToMain();
        } else {
            checkDefaultPermissions();
        }
    }

    private void goToMain() {
        Intent intent = new Intent(OnboardingActivity.this, MainActivity.class);
        intent.addFlags(Intent.FLAG_ACTIVITY_NO_ANIMATION);
        startActivity(intent);
        overridePendingTransition(0, 0);
        finish();
    }

    private void doAcceptation() {
        if (mAgreement && mPrivacy) {
            checkBox.setChecked(true);
            checkDefaultPermissions();
        } else {
            checkBox.setChecked(false);
        }
        mPreferences.edit()
                .putBoolean(KEY_ACCEPT_AGREEMENT, mAgreement)
                .putBoolean(KEY_ACCEPT_PRIVACY, mPrivacy)
                .apply();
    }

    private void showPolicyDialog(int layoutResId, int contentResId, boolean isAgreement) {
        final AlertDialog alertDialog = new AlertDialog.Builder(this).create();
        alertDialog.show();
        alertDialog.setCancelable(false);
        Window window = alertDialog.getWindow();
        if (window != null) {
            window.setBackgroundDrawableResource(android.R.color.transparent);
            window.setContentView(layoutResId);
            window.setGravity(Gravity.CENTER);
            window.setWindowAnimations(R.style.DialogAnimFadeInFadeOut);

            TextView tvContent = window.findViewById(R.id.tv_content);
            Button tvCancel = window.findViewById(R.id.tv_cancel);
            Button tvAgree = window.findViewById(R.id.tv_agree);
            SpannableStringBuilder ssb = new SpannableStringBuilder();
            ssb.append(getResources().getString(contentResId));
            tvContent.setMovementMethod(LinkMovementMethod.getInstance());
            tvContent.setText(ssb, TextView.BufferType.SPANNABLE);

            tvCancel.setOnClickListener(v -> {
                if (isAgreement) {
                    mAgreement = false;
                } else {
                    mPrivacy = false;
                }
                doAcceptation();
                alertDialog.cancel();
            });

            tvAgree.setOnClickListener(v -> {
                if (isAgreement) {
                    mAgreement = true;
                } else {
                    mPrivacy = true;
                }
                doAcceptation();
                alertDialog.cancel();
            });
        }
    }

    @SuppressLint("ClickableViewAccessibility")
    private void checkAgreementAndPrivacy() {
        mPrivacy = mPreferences.getBoolean(KEY_ACCEPT_PRIVACY, false);
        mAgreement = mPreferences.getBoolean(KEY_ACCEPT_AGREEMENT, false);

        checkBox = findViewById(R.id.check_agreement);
        checkBox.setOnTouchListener((v, event) -> {
            if (v instanceof TextView) {
                TextView text = (TextView) v;
                MovementMethod method = text.getMovementMethod();
                if (method != null && text.getText() instanceof Spannable
                        && event.getAction() == MotionEvent.ACTION_UP) {
                    if (method.onTouchEvent(text, (Spannable) text.getText(), event)) {
                        event.setAction(MotionEvent.ACTION_CANCEL);
                    }
                }
            }
            return false;
        });
        checkBox.setOnCheckedChangeListener((buttonView, isChecked) -> {
            if (isChecked) {
                if (!mPrivacy || !mAgreement) {
                    GoUtils.DisplayToast(this, getResources().getString(R.string.app_error_read));
                    checkBox.setChecked(false);
                }
            } else {
                mPrivacy = false;
                mAgreement = false;
            }
        });

        String str = getString(R.string.app_agreement_privacy);
        checkBox.setText(getSpannableStringBuilder(str));
        checkBox.setMovementMethod(LinkMovementMethod.getInstance());

        if (mPrivacy && mAgreement) {
            checkBox.setChecked(true);
            checkDefaultPermissions();
        } else {
            checkBox.setChecked(false);
        }
    }

    @NonNull
    private SpannableStringBuilder getSpannableStringBuilder(String str) {
        SpannableStringBuilder builder = new SpannableStringBuilder(str);
        int agreementStart = str.indexOf("《");
        int agreementEnd = str.indexOf("》") + 1;
        builder.setSpan(new PolicySpan(true), agreementStart, agreementEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);

        int privacyStart = str.indexOf("《", agreementEnd);
        int privacyEnd = str.indexOf("》", agreementEnd) + 1;
        builder.setSpan(new PolicySpan(false), privacyStart, privacyEnd, Spannable.SPAN_EXCLUSIVE_EXCLUSIVE);
        return builder;
    }

    private class PolicySpan extends ClickableSpan {
        private final boolean mIsAgreement;

        PolicySpan(boolean isAgreement) {
            this.mIsAgreement = isAgreement;
        }

        @Override
        public void onClick(@NonNull View widget) {
            if (mIsAgreement) {
                showPolicyDialog(R.layout.user_agreement, R.string.app_agreement_content, true);
            } else {
                showPolicyDialog(R.layout.user_privacy, R.string.app_privacy_content, false);
            }
        }

        @Override
        public void updateDrawState(@NonNull TextPaint ds) {
            ds.setColor(getResources().getColor(R.color.colorPrimary, OnboardingActivity.this.getTheme()));
            ds.setUnderlineText(false);
        }
    }
}
