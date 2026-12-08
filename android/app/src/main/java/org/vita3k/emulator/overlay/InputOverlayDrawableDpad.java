/*
 * Copyright 2016 Dolphin Emulator Project
 * SPDX-License-Identifier: GPL-2.0-or-later
 */

package org.vita3k.emulator.overlay;

import android.content.res.Resources;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Path;
import android.graphics.Rect;
import android.graphics.drawable.BitmapDrawable;
import android.view.MotionEvent;

/**
 * Custom {@link BitmapDrawable} that is capable
 * of storing it's own ID.
 */
public final class InputOverlayDrawableDpad
{
  // The legacy ID identifying what type of button this Drawable represents.
  private int mLegacyId;
  private int[] mControls = new int[4];
  private int mTrackId;
  private int mPreviousTouchX, mPreviousTouchY;
  private int mControlPositionX, mControlPositionY;
  private int mWidth;
  private int mHeight;
  private BitmapDrawable mDefaultStateBitmap;
  private BitmapDrawable mPressedOneDirectionStateBitmap;
  private BitmapDrawable mPressedTwoDirectionsStateBitmap;
  private int mPressState = STATE_DEFAULT;
  private boolean mCanvasStyle = false;
  private final Rect mCanvasBounds = new Rect();
  private int mCanvasOpacity = 255;
  private final Paint mCanvasFill = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mCanvasStroke = new Paint(Paint.ANTI_ALIAS_FLAG);
  private final Paint mCanvasArrow = new Paint(Paint.ANTI_ALIAS_FLAG);

  public static final int STATE_DEFAULT = 0;
  public static final int STATE_PRESSED_UP = 1;
  public static final int STATE_PRESSED_DOWN = 2;
  public static final int STATE_PRESSED_LEFT = 3;
  public static final int STATE_PRESSED_RIGHT = 4;
  public static final int STATE_PRESSED_UP_LEFT = 5;
  public static final int STATE_PRESSED_UP_RIGHT = 6;
  public static final int STATE_PRESSED_DOWN_LEFT = 7;
  public static final int STATE_PRESSED_DOWN_RIGHT = 8;

  /**
   * Constructor
   *
   * @param res                             {@link Resources} instance.
   * @param defaultStateBitmap              {@link Bitmap} of the default state.
   * @param pressedOneDirectionStateBitmap  {@link Bitmap} of the pressed state in one direction.
   * @param pressedTwoDirectionsStateBitmap {@link Bitmap} of the pressed state in two direction.
   * @param legacyId                        Legacy identifier (ButtonType) for the up button.
   * @param upControl                       Control identifier for the up button.
   * @param downControl                     Control identifier for the down button.
   * @param leftControl                     Control identifier for the left button.
   * @param rightControl                    Control identifier for the right button.
   */
  public InputOverlayDrawableDpad(Resources res, Bitmap defaultStateBitmap,
          Bitmap pressedOneDirectionStateBitmap, Bitmap pressedTwoDirectionsStateBitmap,
          int legacyId, int upControl, int downControl, int leftControl, int rightControl)
  {
    this(res, defaultStateBitmap, pressedOneDirectionStateBitmap,
            pressedTwoDirectionsStateBitmap, legacyId, upControl, downControl,
            leftControl, rightControl, false);
  }

  public InputOverlayDrawableDpad(Resources res, Bitmap defaultStateBitmap,
          Bitmap pressedOneDirectionStateBitmap, Bitmap pressedTwoDirectionsStateBitmap,
          int legacyId, int upControl, int downControl, int leftControl, int rightControl,
          boolean canvasStyle)
  {
    mTrackId = -1;
    mCanvasStyle = canvasStyle;
    mDefaultStateBitmap = new BitmapDrawable(res, defaultStateBitmap);
    mPressedOneDirectionStateBitmap = new BitmapDrawable(res, pressedOneDirectionStateBitmap);
    mPressedTwoDirectionsStateBitmap = new BitmapDrawable(res, pressedTwoDirectionsStateBitmap);

    mWidth = mDefaultStateBitmap.getIntrinsicWidth();
    mHeight = mDefaultStateBitmap.getIntrinsicHeight();

    mLegacyId = legacyId;
    mControls[0] = upControl;
    mControls[1] = downControl;
    mControls[2] = leftControl;
    mControls[3] = rightControl;
  }

  public void draw(Canvas canvas)
  {
    if (mCanvasStyle) { drawCanvasDpad(canvas); return; }
    int px = mControlPositionX + (getWidth() / 2);
    int py = mControlPositionY + (getHeight() / 2);
    switch (mPressState)
    {
      case STATE_DEFAULT:
        mDefaultStateBitmap.draw(canvas);
        break;
      case STATE_PRESSED_UP:
        mPressedOneDirectionStateBitmap.draw(canvas);
        break;
      case STATE_PRESSED_RIGHT:
        canvas.save();
        canvas.rotate(90, px, py);
        mPressedOneDirectionStateBitmap.draw(canvas);
        canvas.restore();
        break;
      case STATE_PRESSED_DOWN:
        canvas.save();
        canvas.rotate(180, px, py);
        mPressedOneDirectionStateBitmap.draw(canvas);
        canvas.restore();
        break;
      case STATE_PRESSED_LEFT:
        canvas.save();
        canvas.rotate(270, px, py);
        mPressedOneDirectionStateBitmap.draw(canvas);
        canvas.restore();
        break;
      case STATE_PRESSED_UP_LEFT:
        mPressedTwoDirectionsStateBitmap.draw(canvas);
        break;
      case STATE_PRESSED_UP_RIGHT:
        canvas.save();
        canvas.rotate(90, px, py);
        mPressedTwoDirectionsStateBitmap.draw(canvas);
        canvas.restore();
        break;
      case STATE_PRESSED_DOWN_RIGHT:
        canvas.save();
        canvas.rotate(180, px, py);
        mPressedTwoDirectionsStateBitmap.draw(canvas);
        canvas.restore();
        break;
      case STATE_PRESSED_DOWN_LEFT:
        canvas.save();
        canvas.rotate(270, px, py);
        mPressedTwoDirectionsStateBitmap.draw(canvas);
        canvas.restore();
        break;
    }
  }

  private void drawCanvasDpad(Canvas canvas)
  {
    if (mCanvasBounds.isEmpty()) return;
    float cx=mCanvasBounds.centerX(), cy=mCanvasBounds.centerY();
    float r=Math.min(mCanvasBounds.width(),mCanvasBounds.height())*0.46f;
    int a=mCanvasOpacity;
    mCanvasFill.setStyle(Paint.Style.FILL); mCanvasFill.setColor(0xE90D151D);
    mCanvasFill.setAlpha(Math.round(Color.alpha(0xE90D151D)*a/255.0f));
    canvas.drawCircle(cx,cy+r*0.06f,r,mCanvasFill);
    mCanvasStroke.setStyle(Paint.Style.STROKE); mCanvasStroke.setStrokeWidth(Math.max(2,r*0.065f));
    mCanvasStroke.setColor(0xFFD1A45C); mCanvasStroke.setAlpha(a);
    canvas.drawCircle(cx,cy,r*0.98f,mCanvasStroke);
    mCanvasStroke.setStrokeWidth(Math.max(1,r*0.022f)); mCanvasStroke.setColor(0x778EA4B5);
    mCanvasStroke.setAlpha(Math.round(0x77*a/255.0f));
    canvas.drawCircle(cx,cy,r*0.77f,mCanvasStroke);
    canvas.drawLine(cx-r*0.68f,cy,cx+r*0.68f,cy,mCanvasStroke);
    canvas.drawLine(cx,cy-r*0.68f,cx,cy+r*0.68f,mCanvasStroke);
    drawCanvasDirection(canvas,cx,cy,r,0,directionActive(STATE_PRESSED_UP));
    drawCanvasDirection(canvas,cx,cy,r,90,directionActive(STATE_PRESSED_RIGHT));
    drawCanvasDirection(canvas,cx,cy,r,180,directionActive(STATE_PRESSED_DOWN));
    drawCanvasDirection(canvas,cx,cy,r,270,directionActive(STATE_PRESSED_LEFT));
    mCanvasFill.setColor(0xFFB84437); mCanvasFill.setAlpha(a);
    canvas.drawCircle(cx,cy,r*0.105f,mCanvasFill);
  }
  private boolean directionActive(int d)
  {
    switch(d) {
      case STATE_PRESSED_UP: return mPressState==STATE_PRESSED_UP || mPressState==STATE_PRESSED_UP_LEFT || mPressState==STATE_PRESSED_UP_RIGHT;
      case STATE_PRESSED_RIGHT: return mPressState==STATE_PRESSED_RIGHT || mPressState==STATE_PRESSED_UP_RIGHT || mPressState==STATE_PRESSED_DOWN_RIGHT;
      case STATE_PRESSED_DOWN: return mPressState==STATE_PRESSED_DOWN || mPressState==STATE_PRESSED_DOWN_LEFT || mPressState==STATE_PRESSED_DOWN_RIGHT;
      case STATE_PRESSED_LEFT: return mPressState==STATE_PRESSED_LEFT || mPressState==STATE_PRESSED_UP_LEFT || mPressState==STATE_PRESSED_DOWN_LEFT;
      default: return false;
    }
  }
  private void drawCanvasDirection(Canvas canvas,float cx,float cy,float r,float angle,boolean pressed)
  {
    canvas.save(); canvas.rotate(angle,cx,cy);
    Path p=new Path(); p.moveTo(cx,cy-r*0.91f); p.lineTo(cx-r*0.22f,cy-r*0.48f);
    p.lineTo(cx-r*0.085f,cy-r*0.48f); p.lineTo(cx-r*0.085f,cy-r*0.15f);
    p.lineTo(cx+r*0.085f,cy-r*0.15f); p.lineTo(cx+r*0.085f,cy-r*0.48f);
    p.lineTo(cx+r*0.22f,cy-r*0.48f); p.close();
    mCanvasArrow.setStyle(Paint.Style.FILL); mCanvasArrow.setColor(pressed?0xFFFFC36E:0xFF8796A1);
    mCanvasArrow.setAlpha(mCanvasOpacity); canvas.drawPath(p,mCanvasArrow); canvas.restore();
  }

  public int getLegacyId()
  {
    return mLegacyId;
  }

  /**
   * Gets one of the InputOverlayDrawableDpad's control IDs.
   */
  public int getControl(int direction)
  {
    return mControls[direction];
  }

  public void setTrackId(int trackId)
  {
    mTrackId = trackId;
  }

  public int getTrackId()
  {
    return mTrackId;
  }

  public void onConfigureTouch(MotionEvent event)
  {
    switch (event.getAction())
    {
      case MotionEvent.ACTION_DOWN:
        mPreviousTouchX = (int) event.getX();
        mPreviousTouchY = (int) event.getY();
        break;
      case MotionEvent.ACTION_MOVE:
        mControlPositionX += (int) event.getX() - mPreviousTouchX;
        mControlPositionY += (int) event.getY() - mPreviousTouchY;
        setBounds(mControlPositionX, mControlPositionY, getWidth() + mControlPositionX,
                getHeight() + mControlPositionY);
        mPreviousTouchX = (int) event.getX();
        mPreviousTouchY = (int) event.getY();
        break;
    }
  }

  public void setPosition(int x, int y)
  {
    mControlPositionX = x;
    mControlPositionY = y;
  }

  public void setBounds(int left, int top, int right, int bottom)
  {
    if (mCanvasStyle) mCanvasBounds.set(left, top, right, bottom);
    mDefaultStateBitmap.setBounds(left, top, right, bottom);
    mPressedOneDirectionStateBitmap.setBounds(left, top, right, bottom);
    mPressedTwoDirectionsStateBitmap.setBounds(left, top, right, bottom);
  }

  public void setOpacity(int value)
  {
    mCanvasOpacity=Math.max(0,Math.min(255,value));
    mDefaultStateBitmap.setAlpha(value);
    mPressedOneDirectionStateBitmap.setAlpha(value);
    mPressedTwoDirectionsStateBitmap.setAlpha(value);
  }

  public Rect getBounds()
  {
    return mCanvasStyle ? mCanvasBounds : mDefaultStateBitmap.getBounds();
  }

  public int getWidth()
  {
    return mWidth;
  }

  public int getHeight()
  {
    return mHeight;
  }

  public void setState(int pressState)
  {
    mPressState = pressState;
  }
}
