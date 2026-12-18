/**
 * The REPL demo application: {@link com.example.cashregister.app.repl.ReplApplication} starts Spring Boot, and
 * {@link com.example.cashregister.app.repl.CompleteRepl} loops over one prompt per value (subclasses of
 * {@link com.example.cashregister.app.repl.PromptBase}), which store the values in
 * {@link com.example.cashregister.app.repl.ReplState}, and prints the change with
 * {@link com.example.cashregister.app.repl.ReplWorkflowRunner}. A mistyped value is reported and asked for again by
 * {@link com.example.cashregister.app.repl.ReplRetry}. The console is
 * {@link com.example.cashregister.app.repl.ReplInputOutput}, over the streams of
 * {@link com.example.cashregister.app.repl.ReplIoConfig}.
 */
package com.example.cashregister.app.repl;
