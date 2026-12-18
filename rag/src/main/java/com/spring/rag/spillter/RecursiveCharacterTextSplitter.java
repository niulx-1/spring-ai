package com.spring.rag.spillter;

import org.springframework.ai.transformer.splitter.TextSplitter;

import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class RecursiveCharacterTextSplitter extends TextSplitter {
    private final int chunkSize;
    private final String[] separators;

    public RecursiveCharacterTextSplitter() {
        this(1024);
    }

    public RecursiveCharacterTextSplitter(int chunkSize) {
        this(chunkSize, (String[]) null);
    }

    public RecursiveCharacterTextSplitter(int chunkSize, String[] separators) {
        if (chunkSize <= 0) {
            throw new IllegalArgumentException("Chunk size must be positive");
        } else {
            this.chunkSize = chunkSize;
            this.separators = (String[]) Objects.requireNonNullElse(separators, new String[]{"\n\n", "\n", "。", "！", "？", "；", "，", " "});
        }
    }

    public List<String> splitText(String text) {
        List<String> chunks = new ArrayList();
        this.splitText(text, 0, chunks);
        return chunks;
    }

    private void splitText(String text, int separatorIndex, List<String> chunks) {
        if (!text.isEmpty()) {
            if (text.length() <= this.chunkSize) {
                chunks.add(text);
            } else if (separatorIndex >= this.separators.length) {
                for (int i = 0; i < text.length(); i += this.chunkSize) {
                    int end = Math.min(i + this.chunkSize, text.length());
                    chunks.add(text.substring(i, end));
                }

            } else {
                String separator = this.separators[separatorIndex];
                String[] splits;
                if (separator.isEmpty()) {
                    splits = new String[text.length()];

                    for (int i = 0; i < text.length(); ++i) {
                        splits[i] = String.valueOf(text.charAt(i));
                    }
                } else {
                    splits = text.split(separator);
                }

                for (String split : splits) {
                    if (split.length() > this.chunkSize) {
                        this.splitText(split, separatorIndex + 1, chunks);
                    } else {
                        chunks.add(split);
                    }
                }

            }
        }
    }
}
