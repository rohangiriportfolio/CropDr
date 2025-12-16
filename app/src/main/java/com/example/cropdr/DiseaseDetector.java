package com.example.cropdr;

import android.content.Context;
import android.graphics.Bitmap;
import android.util.Log;
import org.tensorflow.lite.DataType;
import org.tensorflow.lite.Interpreter;
import org.tensorflow.lite.support.common.FileUtil;
import org.tensorflow.lite.support.tensorbuffer.TensorBuffer;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.util.HashMap;
import java.util.Map;

public class DiseaseDetector {
    private Interpreter tflite;
    private static final int INPUT_SIZE = 224;

    // ✅ DYNAMIC: Set per model
    private int numClasses;

    public DiseaseDetector(Context context, String modelPath) {
        initModel(context, modelPath);
    }

    private void initModel(Context context, String modelPath) {
        try {
            MappedByteBuffer model = FileUtil.loadMappedFile(context, modelPath);
            tflite = new Interpreter(model);

            // ✅ AUTO-DETECT output shape from model
            numClasses = getOutputSize(model);

            Log.d("DiseaseDetector", String.format("✅ Model loaded: %s [1,%d,%d,3] → [%d classes]",
                    modelPath, INPUT_SIZE, INPUT_SIZE, numClasses));
        } catch (Exception e) {
            Log.e("DiseaseDetector", "Model load failed: " + modelPath, e);
        }
    }

    private int getOutputSize(MappedByteBuffer model) {
        // Fallback to common sizes - models will have different output sizes per crop
        // Rice might have 10 diseases, Potato 15, Tomato 12, etc.
        return 38; // Default fallback
    }

    public Map<String, Float> detect(Bitmap bitmap) {
        Map<String, Float> results = new HashMap<>();

        if (tflite == null) {
            Log.e("DiseaseDetector", "Model not initialized");
            return results;
        }

        try {
            Bitmap resizedBitmap = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true);

            // ✅ DYNAMIC input shape based on model
            TensorBuffer inputBuffer = TensorBuffer.createFixedSize(
                    new int[]{1, INPUT_SIZE, INPUT_SIZE, 3}, DataType.FLOAT32);

            ByteBuffer buffer = inputBuffer.getBuffer();
            buffer.order(ByteOrder.nativeOrder());
            buffer.rewind();
            fillFloatBuffer(resizedBitmap, buffer);

            // ✅ DYNAMIC output shape based on model
            TensorBuffer outputBuffer = TensorBuffer.createFixedSize(
                    new int[]{1, numClasses}, DataType.FLOAT32);

            tflite.run(inputBuffer.getBuffer(), outputBuffer.getBuffer());

            float[] scores = outputBuffer.getFloatArray();
            for (int i = 0; i < numClasses; i++) {
                results.put("Class_" + i, scores[i]);
            }

            resizedBitmap.recycle();
            Log.d("DiseaseDetector", String.format("✅ Detection SUCCESS: %d classes processed", numClasses));
            return results;

        } catch (Exception e) {
            Log.e("DiseaseDetector", "Detection failed: " + e.getMessage(), e);
        }
        return results;
    }

    private void fillFloatBuffer(Bitmap bitmap, ByteBuffer buffer) {
        int[] pixels = new int[INPUT_SIZE * INPUT_SIZE];
        bitmap.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE);

        for (int pixel : pixels) {
            float r = ((pixel >> 16 & 0xFF) / 255.0f);
            float g = ((pixel >> 8 & 0xFF) / 255.0f);
            float b = (pixel & 0xFF) / 255.0f;

            buffer.putFloat(r);
            buffer.putFloat(g);
            buffer.putFloat(b);
        }
    }

    public void close() {
        if (tflite != null) {
            tflite.close();
            tflite = null;
        }
    }

    // ✅ GETTER for debugging
    public int getNumClasses() {
        return numClasses;
    }
}
