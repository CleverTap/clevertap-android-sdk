package com.clevertap.android.sdk.inapp

import kotlin.test.assertEquals
import kotlin.test.assertTrue
import org.junit.Test

class InAppWebFontScaleTest {

    @Test
    fun `nothing is added at the default font size`() {
        assertEquals("", InAppWebFontScale.styleFor(1.0f))
    }

    @Test
    fun `nothing is added when the font size is smaller than the default`() {
        assertEquals("", InAppWebFontScale.styleFor(0.85f))
    }

    @Test
    fun `nothing is added when the font size rounds to 100 percent`() {
        assertEquals("", InAppWebFontScale.styleFor(1.004f))
    }

    @Test
    fun `the font scale is passed as a css variable and as the root font size`() {
        val style = InAppWebFontScale.styleFor(1.5f)

        assertTrue(style.startsWith("<style>"))
        assertTrue(style.endsWith("</style>"))
        assertTrue(style.contains("--ct-font-scale:1.5"))
        assertTrue(style.contains("html{font-size:150%}"))
    }

    @Test
    fun `the style is exactly what the docs describe`() {
        assertEquals(
            "<style>:root{--ct-font-scale:1.5}html{font-size:150%}</style>",
            InAppWebFontScale.styleFor(1.5f),
        )
    }

    @Test
    fun `a scale like 1_3 keeps its decimal value`() {
        val style = InAppWebFontScale.styleFor(1.3f)

        assertTrue(style.contains("--ct-font-scale:1.3"))
        assertTrue(style.contains("html{font-size:130%}"))
    }

    @Test
    fun `the font scale is capped at 200 percent`() {
        val style = InAppWebFontScale.styleFor(4.0f)

        assertTrue(style.contains("--ct-font-scale:2.0"))
        assertTrue(style.contains("html{font-size:200%}"))
    }

    private val style = "<style>x</style>"

    @Test
    fun `addTo puts the style after a plain head tag`() {
        assertEquals("<html><head>$style</head></html>", InAppWebFontScale.addTo("<html><head></head></html>", style))
    }

    @Test
    fun `addTo finds a head tag in capital letters or with attributes`() {
        assertEquals("<HEAD>$style</HEAD>", InAppWebFontScale.addTo("<HEAD></HEAD>", style))
        assertEquals("<head lang=\"en\">$style", InAppWebFontScale.addTo("<head lang=\"en\">", style))
    }

    @Test
    fun `addTo does not stop at a greater than sign inside a quoted attribute`() {
        assertEquals(
            "<HEAD data-note=\">\">$style</HEAD>",
            InAppWebFontScale.addTo("<HEAD data-note=\">\"></HEAD>", style),
        )
        assertEquals(
            "<html lang='>' class=\"a>b\">$style<body>x</body>",
            InAppWebFontScale.addTo("<html lang='>' class=\"a>b\"><body>x</body>", style),
        )
    }

    @Test
    fun `addTo skips a head or html tag that is only written inside a comment`() {
        assertEquals(
            "<!DOCTYPE html>$style<!-- <HEAD> --><p>x</p>",
            InAppWebFontScale.addTo("<!DOCTYPE html><!-- <HEAD> --><p>x</p>", style),
        )
        assertEquals(
            "<!-- <head> --><HEAD lang=\"en\">$style<title>t</title>",
            InAppWebFontScale.addTo("<!-- <head> --><HEAD lang=\"en\"><title>t</title>", style),
        )
        assertEquals(
            "<!--\n<html>\n--><html>$style<body>x</body>",
            InAppWebFontScale.addTo("<!--\n<html>\n--><html><body>x</body>", style),
        )
    }

    @Test
    fun `addTo does not take a header tag for a head tag`() {
        assertEquals("<html>$style<header>x</header>", InAppWebFontScale.addTo("<html><header>x</header>", style))
    }

    @Test
    fun `addTo uses the html tag when there is no head`() {
        assertEquals(
            "<html lang=\"en\">$style<body>x</body>",
            InAppWebFontScale.addTo("<html lang=\"en\"><body>x</body>", style),
        )
    }

    @Test
    fun `addTo keeps the doctype first when there is no head or html tag`() {
        assertEquals(
            "<!DOCTYPE html>$style<body>x</body>",
            InAppWebFontScale.addTo("<!DOCTYPE html><body>x</body>", style),
        )
        assertEquals(
            "  <!doctype html>$style<p>x</p>",
            InAppWebFontScale.addTo("  <!doctype html><p>x</p>", style),
        )
    }

    @Test
    fun `addTo keeps the doctype first when comments or a byte order mark come before it`() {
        assertEquals(
            "<!--intro--><!DOCTYPE html>$style<p>x</p>",
            InAppWebFontScale.addTo("<!--intro--><!DOCTYPE html><p>x</p>", style),
        )
        assertEquals(
            "\uFEFF<!DOCTYPE html>$style<p>x</p>",
            InAppWebFontScale.addTo("\uFEFF<!DOCTYPE html><p>x</p>", style),
        )
        assertEquals(
            "<!-- a -->\n<!-- b\nmulti line -->\n<!doctype html>$style<p>x</p>",
            InAppWebFontScale.addTo("<!-- a -->\n<!-- b\nmulti line -->\n<!doctype html><p>x</p>", style),
        )
    }

    @Test
    fun `addTo does not take a doctype that is only written inside a comment`() {
        // There is no real doctype here, so the style goes at the very start.
        assertEquals(
            "$style<!-- <!DOCTYPE html> --><p>x</p>",
            InAppWebFontScale.addTo("<!-- <!DOCTYPE html> --><p>x</p>", style),
        )
    }

    @Test
    fun `addTo puts the style at the very start of a page with no tags at all`() {
        assertEquals("${style}<p>x</p>", InAppWebFontScale.addTo("<p>x</p>", style))
    }

    @Test
    fun `addTo leaves the page as it is when there is no style`() {
        assertEquals("<p>x</p>", InAppWebFontScale.addTo("<p>x</p>", ""))
    }

    @Test
    fun `addTo handles a very long tag attribute and many attributes`() {
        val longValue = "a".repeat(300_000)
        val noHead = "<html data-x=\"$longValue\"><body>x</body></html>"
        assertEquals(
            "<html data-x=\"$longValue\">$style<body>x</body></html>",
            InAppWebFontScale.addTo(noHead, style),
        )

        val manyAttributes = (1..5_000).joinToString(" ") { "d$it=\"v\"" }
        assertEquals(
            "<head $manyAttributes>$style</head>",
            InAppWebFontScale.addTo("<head $manyAttributes></head>", style),
        )
    }

    @Test
    fun `addTo handles a big page with many comments`() {
        val page = "<!-- c -->".repeat(20_000) + "<head></head><body>x</body>"
        val result = InAppWebFontScale.addTo(page, style)

        assertTrue(result.contains("<head>$style</head>"))
        assertEquals(page.length + style.length, result.length)
    }
}
