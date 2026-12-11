package dev.k770.launcher;

import java.util.Locale;

/** Platform-free bounded calculator; never evaluates Java or scripts. */
public final class CalculatorEngine {
    private final String source;
    private final double ans;
    private int at, depth;
    public CalculatorEngine(String source, double ans) {
        this.source = source.toLowerCase(Locale.US).replace('×', '*').replace('÷', '/').replace('−', '-');
        this.ans = ans;
    }
    public double parse() {
        if (source.length() > 2048) fail("Expression is too long");
        if (source.trim().isEmpty()) fail("Enter an expression");
        double value = sum(); space();
        if (at != source.length()) fail("Unexpected input at " + (at + 1));
        return finite(value);
    }
    private void space() { while (at < source.length() && Character.isWhitespace(source.charAt(at))) at++; }
    private boolean take(char c) {
        space(); if (at < source.length() && source.charAt(at) == c) { at++; return true; } return false;
    }
    private double sum() {
        double n = product();
        while (true) {
            if (take('+')) n = finite(n + product());
            else if (take('-')) n = finite(n - product()); else return n;
        }
    }
    private double product() {
        double n = unary();
        while (true) {
            if (take('*')) n = finite(n * unary());
            else if (take('/')) { double d = unary(); if (d == 0) fail("Division by zero"); n = finite(n / d); }
            else if (take('%')) { double d = unary(); if (d == 0) fail("Remainder by zero"); n = finite(n % d); }
            else return n;
        }
    }
    private double unary() {
        if (++depth > 64) fail("Expression nesting is too deep");
        double n;
        if (take('+')) n = unary(); else if (take('-')) n = -unary();
        else { n = primary(); if (take('^')) n = finite(Math.pow(n, unary())); }
        depth--; return n;
    }
    private double primary() {
        if (take('(')) { double n = sum(); if (!take(')')) fail("Missing )"); return n; }
        space(); int start = at;
        if (at < source.length() && (Character.isDigit(source.charAt(at)) || source.charAt(at) == '.')) {
            while (at < source.length() && (Character.isDigit(source.charAt(at)) || source.charAt(at) == '.')) at++;
            if (at < source.length() && source.charAt(at) == 'e') {
                at++; if (at < source.length() && (source.charAt(at) == '+' || source.charAt(at) == '-')) at++;
                while (at < source.length() && Character.isDigit(source.charAt(at))) at++;
            }
            try { return finite(Double.parseDouble(source.substring(start, at))); }
            catch (NumberFormatException e) { fail("Invalid number"); }
        }
        while (at < source.length() && Character.isLetter(source.charAt(at))) at++;
        String name = source.substring(start, at);
        if (name.equals("pi")) return Math.PI;
        if (name.equals("e")) return Math.E;
        if (name.equals("ans")) return finite(ans);
        if (name.isEmpty()) fail("Expected a number at " + (at + 1));
        if (!take('(')) fail("Use parentheses after " + name);
        double n = sum(); if (!take(')')) fail("Missing )");
        switch (name) {
            case "sqrt": return finite(Math.sqrt(n));
            case "abs": return Math.abs(n);
            case "sin": return finite(Math.sin(Math.toRadians(n)));
            case "cos": return finite(Math.cos(Math.toRadians(n)));
            case "tan":
                if (Math.abs(Math.cos(Math.toRadians(n))) < 1e-14) fail("Tangent is undefined here");
                return finite(Math.tan(Math.toRadians(n)));
            case "log": return finite(Math.log10(n));
            case "ln": return finite(Math.log(n));
            default: fail("Unknown function: " + name); return 0;
        }
    }
    private double finite(double n) {
        if (Double.isNaN(n) || Double.isInfinite(n)) fail("Result is outside the real finite range");
        return n;
    }
    private void fail(String message) { throw new IllegalArgumentException(message); }
}
