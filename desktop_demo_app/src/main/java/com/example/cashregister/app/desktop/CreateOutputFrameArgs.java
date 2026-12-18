package com.example.cashregister.app.desktop;

import lombok.Builder;
import lombok.Getter;

import java.nio.file.Path;

/**
 * Args used to create an output JFrame: the files whose content the frame shows, one pane each.
 * <p>
 * Immutable; built once per processed input, e.g.
 * {@code CreateOutputFrameArgs.builder().inputFile(input).outputFile(output).build()}.
 */
@Builder
@Getter
class CreateOutputFrameArgs {
    // Lombok copies a field's Javadoc to the getter and builder method it generates: the @param tag goes to the
    // builder method and the @return tag to the getter (the field itself keeps neither).
    /**
     * The input file the demo processed; shown in the input pane.
     *
     * @param inputFile The input file the demo processed.
     * @return The input file the demo processed.
     */
    private final Path inputFile;
    /**
     * The file the results were written to; shown in the output pane.
     *
     * @param outputFile The file the results were written to.
     * @return The file the results were written to.
     */
    private final Path outputFile;
    /**
     * The file the error details were written to; shown in the error pane. {@code null} for JSON input, whose
     * frame has no error pane, since its output holds each result's exceptions.
     *
     * @param errorFile The file the error details were written to; {@code null} for JSON input.
     * @return The file the error details were written to; {@code null} for JSON input.
     */
    private final Path errorFile;

    /**
     * Starts a builder, e.g. {@code CreateOutputFrameArgs.builder().inputFile(input).outputFile(output).build()}.
     * <p>
     * Written here, rather than left to Lombok's {@code @Builder}, only so it can carry this Javadoc; Lombok skips
     * generating a builder method that already exists.
     *
     * @return A new, empty builder.
     */
    static CreateOutputFrameArgsBuilder builder() {
        return new CreateOutputFrameArgsBuilder();
    }

    /**
     * Builds {@link CreateOutputFrameArgs}; Lombok's {@code @Builder} generates the field-setting methods
     * ({@code inputFile(...)}, {@code outputFile(...)}, {@code errorFile(...)}) into this class.
     * <p>
     * Declared here, rather than left entirely to Lombok, only so the class and its {@link #build()} method can carry
     * Javadoc; Lombok fills in whatever a declared builder class leaves out.
     */
    static class CreateOutputFrameArgsBuilder {
        /**
         * Creates an empty builder; use {@link CreateOutputFrameArgs#builder()}.
         */
        CreateOutputFrameArgsBuilder() {
        }

        /**
         * Builds the args from the files set on this builder; a file not set is {@code null}.
         *
         * @return The new args.
         */
        CreateOutputFrameArgs build() {
            return new CreateOutputFrameArgs(this.inputFile, this.outputFile, this.errorFile);
        }
    }
}
