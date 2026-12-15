package com.sunyun.anygo.joystick;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.PorterDuff;
import android.graphics.PorterDuffColorFilter;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.graphics.drawable.Drawable;
import android.graphics.drawable.VectorDrawable;
import android.util.AttributeSet;
import android.view.MotionEvent;
import android.view.View;

import androidx.annotation.Nullable;
import androidx.core.content.ContextCompat;

import com.sunyun.anygo.R;

public class RockerView extends View {
    private Paint outerCirclePaint;
    private Paint outerStrokePaint;
    private Paint tickPaint;
    private Paint innerShadowPaint;
    private Paint innerCirclePaint;
    private Paint innerStrokePaint;
    private Paint innerIconPaint;
    /** 内圆中心x坐标 */
    private float innerCenterX;
    /** 内圆中心y坐标 */
    private float innerCenterY;
    /** view中心点x坐标 */
    private float viewCenterX;
    /** view中心点y坐标 */
    private float viewCenterY;
    /** 外圆半径 */
    private int outerCircleRadius;
    /** 内圆半径 */
    private int innerCircleRadius;
    private float density;
    private int activeColor;
    private int inactiveColor;

    private Bitmap mRockerBitmap = null;
    private boolean isAuto = false;
    private boolean isClick = false;
    private float mDownX;
    private float mDownY;

    private RockerViewClickListener mListener;
    private final Context mContext;

    private Rect srcRect = null;
    private Rect dstRect = null;

    public RockerView(Context context) {
        super(context);
        mContext = context;
        init();
    }

    public RockerView(Context context, @Nullable AttributeSet attrs) {
        super(context, attrs);
        mContext = context;
        init();
    }

    private void init() {
        density = mContext.getResources().getDisplayMetrics().density;
        activeColor = ContextCompat.getColor(mContext, R.color.colorPrimary);
        inactiveColor = ContextCompat.getColor(mContext, R.color.text_secondary);

        outerCirclePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        outerCirclePaint.setColor(ContextCompat.getColor(mContext, R.color.joystick_ring_fill));
        outerCirclePaint.setStyle(Paint.Style.FILL);

        outerStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        outerStrokePaint.setColor(ContextCompat.getColor(mContext, R.color.joystick_ring_stroke));
        outerStrokePaint.setStyle(Paint.Style.STROKE);
        outerStrokePaint.setStrokeWidth(1.5f * density);

        tickPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        tickPaint.setColor(0x7094A3B8);
        tickPaint.setStyle(Paint.Style.STROKE);
        tickPaint.setStrokeCap(Paint.Cap.ROUND);
        tickPaint.setStrokeWidth(1.5f * density);

        innerShadowPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerShadowPaint.setColor(0x1F0F172A);
        innerShadowPaint.setStyle(Paint.Style.FILL);

        innerCirclePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerCirclePaint.setColor(Color.WHITE);
        innerCirclePaint.setStyle(Paint.Style.FILL);

        innerStrokePaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerStrokePaint.setStyle(Paint.Style.STROKE);
        innerStrokePaint.setStrokeWidth(2f * density);

        innerIconPaint = new Paint(Paint.ANTI_ALIAS_FLAG);
        innerIconPaint.setFilterBitmap(true);

        isAuto = true;
        updateLockVisualState();
    }

    private void updateLockVisualState() {
        int tintColor = isAuto ? activeColor : inactiveColor;
        innerStrokePaint.setColor(isAuto ? activeColor : ContextCompat.getColor(mContext, R.color.text_muted));
        innerIconPaint.setColorFilter(new PorterDuffColorFilter(tintColor, PorterDuff.Mode.SRC_IN));

        if (mRockerBitmap != null) {
            mRockerBitmap.recycle();
        }
        mRockerBitmap = getBitmap(getContext(), isAuto ? R.drawable.ic_lock_close : R.drawable.ic_lock_open);
        srcRect = new Rect(0, 0, mRockerBitmap.getWidth(), mRockerBitmap.getHeight());
        updateIconBounds();
    }

    private void updateIconBounds() {
        if (innerCircleRadius <= 0) {
            return;
        }
        int half = Math.max(1, Math.round(innerCircleRadius * 0.54f));
        dstRect = new Rect(
                (int) (innerCenterX - half),
                (int) (innerCenterY - half),
                (int) (innerCenterX + half),
                (int) (innerCenterY + half));
    }

    @Override
    protected void onMeasure(int widthMeasureSpec, int heightMeasureSpec) {
        super.onMeasure(widthMeasureSpec, heightMeasureSpec);

        if (dstRect == null) {      // 只需要测量一次即可
            int size = getMeasuredWidth();
            setMeasuredDimension(size, size);

            float inset = 2f * density;
            innerCenterX = (float) size / 2;
            innerCenterY = (float) size / 2;
            viewCenterX = (float) size / 2;
            viewCenterY = (float) size / 2;
            outerCircleRadius = Math.round(size / 2f - inset);
            innerCircleRadius = Math.round(size * 0.23f);
            updateIconBounds();
        }
    }

    @Override
    protected void onDraw(Canvas canvas) {
        super.onDraw(canvas);

        canvas.drawCircle(viewCenterX, viewCenterY, outerCircleRadius, outerCirclePaint);
        canvas.drawCircle(viewCenterX, viewCenterY, outerCircleRadius, outerStrokePaint);

        // 四向极简刻度指示与中心基准点
        float tickOuter = outerCircleRadius - 5f * density;
        float tickInner = outerCircleRadius - 11f * density;
        canvas.drawLine(viewCenterX, viewCenterY - tickOuter, viewCenterX, viewCenterY - tickInner, tickPaint);
        canvas.drawLine(viewCenterX, viewCenterY + tickInner, viewCenterX, viewCenterY + tickOuter, tickPaint);
        canvas.drawLine(viewCenterX - tickOuter, viewCenterY, viewCenterX - tickInner, viewCenterY, tickPaint);
        canvas.drawLine(viewCenterX + tickInner, viewCenterY, viewCenterX + tickOuter, viewCenterY, tickPaint);
        canvas.drawCircle(viewCenterX, viewCenterY, 2f * density, tickPaint);

        // 内摇杆球体（微阴影 + 白底 + 状态描边 + 锁图标）
        canvas.drawCircle(innerCenterX, innerCenterY + 1.5f * density, innerCircleRadius + 1.5f * density, innerShadowPaint);
        canvas.drawCircle(innerCenterX, innerCenterY, innerCircleRadius, innerCirclePaint);
        canvas.drawCircle(innerCenterX, innerCenterY, innerCircleRadius, innerStrokePaint);
        if (mRockerBitmap != null && dstRect != null) {
            canvas.drawBitmap(mRockerBitmap, srcRect, dstRect, innerIconPaint);
        }
    }

    @Override
    public boolean performClick() {
        super.performClick();
        return true;
    }

    @Override
    public boolean onTouchEvent(MotionEvent event) {
        switch (event.getAction()) {
            case MotionEvent.ACTION_DOWN:
                /* 初始点击不在内圆中则返回 false，让父容器处理悬浮窗拖动 */
                if (event.getX() < innerCenterX - innerCircleRadius || event.getX() > innerCenterX + innerCircleRadius
                        || event.getY() < innerCenterY - innerCircleRadius || event.getY() > innerCircleRadius + innerCenterY) {
                    return false;
                }
                mDownX = event.getX();
                mDownY = event.getY();
                isClick = true;
                break;
            case MotionEvent.ACTION_MOVE:
                if (isClick && Math.hypot(event.getX() - mDownX, event.getY() - mDownY) <= 6f * density) {
                    break;
                }
                isClick = false;
                moveToPosition(event.getX(), event.getY());
                break;
            case MotionEvent.ACTION_UP:
                if (isClick) {
                    isClick = false;
                    toggleLockCtrl();
                    invalidate();
                }
                if (!isAuto) {
                    moveToPosition(viewCenterX, viewCenterY);
                }
                performClick();
                break;
            case MotionEvent.ACTION_CANCEL:
                isClick = false;
                if (!isAuto) {
                    moveToPosition(viewCenterX, viewCenterY);
                }
                break;
        }

        return true;
    }

    private void moveToPosition(float x, float y) {
        float distance = (float) Math.sqrt(Math.pow(x - viewCenterX, 2) + Math.pow(y - viewCenterY, 2)); //触摸点与view中心距离
        int maxRadius = outerCircleRadius - innerCircleRadius;

        if (distance < maxRadius) {
            //在自由域之内，触摸点实时作为内圆圆心
            innerCenterX = x;
            innerCenterY = y;
        } else {
            //在自由域之外，内圆圆心在触摸点与外圆圆心的线段上
            //相似三角形的性质，两个相似三角形各边比例相等得到等式
            innerCenterX = (x - viewCenterX) * maxRadius / distance + viewCenterX;
            innerCenterY = (y - viewCenterY) * maxRadius / distance + viewCenterY;
        }

        updateIconBounds();
        invalidate();
        double angle = Math.toDegrees(Math.atan2((innerCenterX - viewCenterX), (innerCenterY - viewCenterY))) - 90;
        double r = Math.sqrt(Math.pow(innerCenterX - viewCenterX, 2) + Math.pow(innerCenterY - viewCenterY, 2)) / maxRadius;
        if (mListener != null) {
            mListener.clickAngleInfo(true, angle, r);
        }
    }

    private static Bitmap getBitmap(VectorDrawable vectorDrawable) {
        Bitmap bitmap = Bitmap.createBitmap(vectorDrawable.getIntrinsicWidth(),
                vectorDrawable.getIntrinsicHeight(), Bitmap.Config.ARGB_8888);
        Canvas canvas = new Canvas(bitmap);
        vectorDrawable.setBounds(0, 0, canvas.getWidth(), canvas.getHeight());
        vectorDrawable.draw(canvas);
        return bitmap;
    }

    private static Bitmap getBitmap(Context context, int drawableId) {
        Drawable drawable = ContextCompat.getDrawable(context, drawableId);
        if (drawable instanceof BitmapDrawable) {
            return BitmapFactory.decodeResource(context.getResources(), drawableId);
        } else if (drawable instanceof VectorDrawable) {
            return getBitmap((VectorDrawable) drawable);
        } else {
            throw new IllegalArgumentException("unsupported drawable type");
        }
    }

    private void toggleLockCtrl() {
        isAuto = !isAuto;
        updateLockVisualState();
    }

    public void setListener(RockerViewClickListener mListener) {
        this.mListener = mListener;
    }

    public interface RockerViewClickListener {
        /**
         * 点击的角度信息
         */
        void clickAngleInfo(boolean auto, double angle, double r);
    }
}
