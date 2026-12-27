package com.proxyvision.ff;

import android.content.Context;
import android.graphics.Bitmap;
import android.graphics.Color;
import org.tensorflow.lite.Interpreter;
import java.io.FileInputStream;
import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.HashMap;
import java.util.Map;

public final class PersonDetector implements AutoCloseable {
  public static final class Target {
    public final float x,y,left,top,right,bottom,score;
    Target(float x,float y,float left,float top,float right,float bottom,float score){
      this.x=x;this.y=y;this.left=left;this.top=top;this.right=right;this.bottom=bottom;this.score=score;
    }
  }
  private final Interpreter engine;
  private final ByteBuffer input=ByteBuffer.allocateDirect(300*300*3).order(ByteOrder.nativeOrder());
  private final int[] pixels=new int[300*300];
  private final float[][][] boxes=new float[1][10][4];
  private final float[][] classes=new float[1][10],scores=new float[1][10];
  private final float[] count=new float[1];
  private final Map<Integer,Object> output=new HashMap<>();

  public PersonDetector(Context context)throws IOException {
    try(android.content.res.AssetFileDescriptor asset=context.getAssets().openFd("detect.tflite");
        FileInputStream stream=new FileInputStream(asset.getFileDescriptor())){
      MappedByteBuffer mapped=stream.getChannel().map(FileChannel.MapMode.READ_ONLY,
          asset.getStartOffset(),asset.getDeclaredLength());
      engine=new Interpreter(mapped,new Interpreter.Options().setNumThreads(3));
    }
    output.put(0,boxes);output.put(1,classes);output.put(2,scores);output.put(3,count);
  }
  private static float clamp(float v){return Math.max(0f,Math.min(1f,v));}
  public synchronized Target detect(Bitmap image,float threshold,float fov) {
    Bitmap square=Bitmap.createScaledBitmap(image,300,300,true);
    square.getPixels(pixels,0,300,0,0,300,300);
    if(square!=image)square.recycle();
    input.rewind();
    for(int rgb:pixels){input.put((byte)Color.red(rgb));input.put((byte)Color.green(rgb));input.put((byte)Color.blue(rgb));}
    input.rewind();
    engine.runForMultipleInputsOutputs(new Object[]{input},output);
    Target best=null;double bestDist=Double.POSITIVE_INFINITY;
    for(int i=0;i<Math.min(10,Math.max(0,Math.round(count[0])));i++){
      int category=Math.round(classes[0][i]);
      if(category!=0 && category!=1 || scores[0][i]<threshold)continue;
      float top=clamp(boxes[0][i][0]),left=clamp(boxes[0][i][1]);
      float bottom=clamp(boxes[0][i][2]),right=clamp(boxes[0][i][3]);
      float h=bottom-top,w=right-left;
      if(h<.018f||w<.009f||(h>.40f&&bottom>.88f))continue;
      float x=(left+right)*.5f,y=top+.16f*h;
      float dx=x-.5f,dy=y-.5f;
      if(Math.abs(dx)>fov*.5f||Math.abs(dy)>fov*.6f)continue;
      double dist=dx*dx+dy*dy-scores[0][i]*.006;
      if(dist<bestDist){bestDist=dist;best=new Target(x,y,left,top,right,bottom,scores[0][i]);}
    }
    return best;
  }
  @Override public void close(){engine.close();}
}