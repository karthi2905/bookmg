package com.bookmg.core.exception;

/**
 * Checked exception thrown when CSV line parsing fails, providing contextual 1-based line number (Day 9).
 */
public class CsvParseException extends Exception {
    private final int lineNumber;
    private final String filePath;

    public CsvParseException(int lineNumber, String filePath, String message) {
        super(String.format("CSV parse error in '%s' at line %d: %s", filePath, lineNumber, message));
        this.lineNumber = lineNumber;
        this.filePath = filePath;
    }

    public CsvParseException(int lineNumber, String filePath, String message, Throwable cause) {
        super(String.format("CSV parse error in '%s' at line %d: %s", filePath, lineNumber, message), cause);
        this.lineNumber = lineNumber;
        this.filePath = filePath;
    }

    public int getLineNumber() {
        return lineNumber;
    }

    public String getFilePath() {
        return filePath;
    }
}
