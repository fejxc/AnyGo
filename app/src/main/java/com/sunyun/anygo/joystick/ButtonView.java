package com.sunyun.anygo.joystick;

import android.content.Context;
import android.util.AttributeSet;
import android.view.LayoutInflater;
import android.widget.ImageButton;
import android.widget.LinearLayout;

import com.sunyun.anygo.R;

public class ButtonView extends LinearLayout {
    private ButtonViewClickListener mListener;
    private boolean isCenter = true;
    private ImageButton btnCenter;
    private boolean isNorth;
    private ImageButton btnNorth;
    private boolean isSouth;
    private ImageButton btnSouth;
    private boolean isWest;
    private ImageButton btnWest;
    private boolean isEast;
    private ImageButton btnEast;
    private boolean isEastNorth;
    private ImageButton btnEastNorth;
    private boolean isEastSouth;
    private ImageButton btnEastSouth;
    private boolean isWestNorth;
    private ImageButton btnWestNorth;
    private boolean isWestSouth;
    private ImageButton btnWestSouth;
    private final Context mContext;

    public ButtonView(Context context, AttributeSet attrs, int defStyleAttr) {
        super(context, attrs, defStyleAttr);
        mContext = context;
        LayoutInflater.from(context).inflate(R.layout.joystick_button, this);

        initButtonView();
    }

    public ButtonView(Context context, AttributeSet attrs) {
        super(context, attrs);
        mContext = context;

        LayoutInflater.from(context).inflate(R.layout.joystick_button, this);
        initButtonView();
    }

    public ButtonView(Context context) {
        super(context);
        mContext = context;

        LayoutInflater.from(context).inflate(R.layout.joystick_button, this);

        initButtonView();
    }

    private int activeColor() {
        return getResources().getColor(R.color.colorAccent, mContext.getTheme());
    }

    private int normalColor() {
        return getResources().getColor(R.color.icon_normal, mContext.getTheme());
    }

    private void clearDirectionStates() {
        int normal = normalColor();
        isNorth = false;
        isSouth = false;
        isWest = false;
        isEast = false;
        isEastNorth = false;
        isEastSouth = false;
        isWestNorth = false;
        isWestSouth = false;
        btnNorth.setColorFilter(normal);
        btnSouth.setColorFilter(normal);
        btnWest.setColorFilter(normal);
        btnEast.setColorFilter(normal);
        btnEastNorth.setColorFilter(normal);
        btnEastSouth.setColorFilter(normal);
        btnWestNorth.setColorFilter(normal);
        btnWestSouth.setColorFilter(normal);
    }

    private void initButtonView() {
        btnCenter = findViewById(R.id.btn_center);
        btnNorth = findViewById(R.id.btn_north);
        btnSouth = findViewById(R.id.btn_south);
        btnWest = findViewById(R.id.btn_west);
        btnEast = findViewById(R.id.btn_east);
        btnEastNorth = findViewById(R.id.btn_north_east);
        btnEastSouth = findViewById(R.id.btn_south_east);
        btnWestNorth = findViewById(R.id.btn_north_west);
        btnWestSouth = findViewById(R.id.btn_south_west);

        clearDirectionStates();

        btnCenter.setOnClickListener(view -> {
            if (!isCenter) {
                isCenter = true;
                btnCenter.setImageResource(R.drawable.ic_lock_close);
                btnCenter.setColorFilter(activeColor());
            } else {
                isCenter = false;
                btnCenter.setImageResource(R.drawable.ic_lock_open);
                btnCenter.setColorFilter(normalColor());

                clearDirectionStates();
                if (mListener != null) {
                    mListener.clickAngleInfo(false, 0, 0);
                }
            }
        });
        /* 默认 */
        isCenter = true;
        btnCenter.setColorFilter(activeColor());

        btnNorth.setOnClickListener(view -> handleDirectionClick(btnNorth, isNorth, 90, () -> isNorth = true));
        btnSouth.setOnClickListener(view -> handleDirectionClick(btnSouth, isSouth, 270, () -> isSouth = true));
        btnWest.setOnClickListener(view -> handleDirectionClick(btnWest, isWest, 180, () -> isWest = true));
        btnEast.setOnClickListener(view -> handleDirectionClick(btnEast, isEast, 0, () -> isEast = true));
        btnEastNorth.setOnClickListener(view -> handleDirectionClick(btnEastNorth, isEastNorth, 45, () -> isEastNorth = true));
        btnEastSouth.setOnClickListener(view -> handleDirectionClick(btnEastSouth, isEastSouth, 315, () -> isEastSouth = true));
        btnWestNorth.setOnClickListener(view -> handleDirectionClick(btnWestNorth, isWestNorth, 135, () -> isWestNorth = true));
        btnWestSouth.setOnClickListener(view -> handleDirectionClick(btnWestSouth, isWestSouth, 225, () -> isWestSouth = true));
    }

    private void handleDirectionClick(ImageButton button, boolean currentlyActive, double angle, Runnable markActive) {
        if (isCenter) {
            if (!currentlyActive) {
                clearDirectionStates();
                markActive.run();
                button.setColorFilter(activeColor());
                if (mListener != null) {
                    mListener.clickAngleInfo(true, angle, 1);
                }
            } else {
                clearDirectionStates();
                if (mListener != null) {
                    mListener.clickAngleInfo(false, angle, 0);
                }
            }
        } else {
            if (mListener != null) {
                mListener.clickAngleInfo(false, angle, 1);
            }
        }
    }

    public void setListener(ButtonViewClickListener mListener) {
        this.mListener = mListener;
    }

    public interface ButtonViewClickListener {
        /**
         * 点击的角度信息
         */
        void clickAngleInfo(boolean auto, double angle, double r);
    }
}
