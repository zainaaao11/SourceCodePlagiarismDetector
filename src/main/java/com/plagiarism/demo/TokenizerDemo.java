package com.plagiarism.demo;

import com.plagiarism.detection.tokenization.JavaTokenizer;
import com.plagiarism.detection.tokenization.PythonTokenizer;
import com.plagiarism.detection.tokenization.Token;
import com.plagiarism.detection.tokenization.Tokenizer;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

public class TokenizerDemo {

    public static void main(String[] args) throws IOException {
        Path path = args.length == 0
                ? Path.of("examples", "Example.java")
                : Path.of(args[0]);

        String source = Files.readString(
                path,
                StandardCharsets.UTF_8
        );

        Tokenizer tokenizer = path.toString().endsWith(".py")
                ? new PythonTokenizer()
                : new JavaTokenizer();

        List<Token> tokens = tokenizer.tokenize(source);

        for (Token token : tokens) {
            System.out.printf(
                    "%-18s %-20s [%d, %d)%n",
                    token.kind(),
                    token.value(),
                    token.startOffset(),
                    token.endOffset()
            );
        }

        System.out.println("Total tokens: " + tokens.size());
    }
}