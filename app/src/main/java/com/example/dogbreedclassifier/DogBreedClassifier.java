package com.example.dogbreedclassifier;

import android.content.Context;
import android.graphics.Bitmap;

import org.tensorflow.lite.Interpreter;

import java.io.BufferedReader;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

public class DogBreedClassifier {

    private static final int INPUT_SIZE = 224;
    private static final int TOP_K = 3;

    private Interpreter interpreter;
    private List<String> labels;

    public static class Result {
        public String label;
        public float confidence;

        public Result(String label, float confidence) {
            this.label = label;
            this.confidence = confidence;
        }
    }

    public DogBreedClassifier(Context context) {
        try {
            interpreter = new Interpreter(loadModelFile(context));

            System.out.println(
                    java.util.Arrays.toString(
                            interpreter.getOutputTensor(0).shape()
                    )
            );

            labels = loadLabels(context);
        } catch (IOException e) {
            e.printStackTrace();
        }
    }

    private MappedByteBuffer loadModelFile(Context context) throws IOException {
        android.content.res.AssetFileDescriptor fd =
                context.getAssets().openFd("model.tflite");
        FileInputStream fis = new FileInputStream(fd.getFileDescriptor());
        FileChannel channel = fis.getChannel();
        return channel.map(FileChannel.MapMode.READ_ONLY,
                fd.getStartOffset(), fd.getDeclaredLength());
    }

    private List<String> loadLabels(Context context) throws IOException {
        List<String> list = new ArrayList<>();
        BufferedReader reader = new BufferedReader(
                new InputStreamReader(context.getAssets().open("labels.txt")));
        String line;
        while ((line = reader.readLine()) != null) {
            list.add(line.trim());
        }
        reader.close();
        return list;
    }

    public Result[] classify(Bitmap bitmap) {
        Bitmap resized = Bitmap.createScaledBitmap(bitmap, INPUT_SIZE, INPUT_SIZE, true);

        // Float32 буфер с нормализацией [0,1]
        ByteBuffer buf = ByteBuffer.allocateDirect(4 * INPUT_SIZE * INPUT_SIZE * 3);
        buf.order(ByteOrder.nativeOrder());

        int[] pixels = new int[INPUT_SIZE * INPUT_SIZE];
        resized.getPixels(pixels, 0, INPUT_SIZE, 0, 0, INPUT_SIZE, INPUT_SIZE);

        for (int pixel : pixels) {
            buf.putFloat(((pixel >> 16) & 0xFF) / 255.0f);
            buf.putFloat(((pixel >> 8) & 0xFF) / 255.0f);
            buf.putFloat((pixel & 0xFF) / 255.0f);
        }

        float[][] output = new float[1][1001];
        interpreter.run(buf, output);
        for (int i = 0; i < 10; i++) {
            System.out.println(i + " = " + output[0][i]);
        }
        int best = 0;

        for (int i = 1; i < output[0].length; i++) {
            if (output[0][i] > output[0][best]) {
                best = i;
            }
        }

        System.out.println("BEST INDEX = " + best);
        System.out.println("BEST SCORE = " + output[0][best]);

        return getTopK(output[0]);
    }

    private Result[] getTopK(float[] probs) {
        Integer[] idx = new Integer[probs.length];
        for (int i = 0; i < idx.length; i++) idx[i] = i;
        Arrays.sort(idx, (a, b) -> Float.compare(probs[b], probs[a]));

        Result[] results = new Result[TOP_K];
        for (int i = 0; i < TOP_K; i++) {
            String label = idx[i] < labels.size() ? labels.get(idx[i]) : "Unknown";
            results[i] = new Result(label, probs[idx[i]]);
        }
        return results;
    }

    public void close() {
        if (interpreter != null) interpreter.close();
    }
}