/*
 * Copyright (C) 2026 Philip Helger (www.helger.com)
 * philip[at]helger[dot]com
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *         http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */
package com.helger.xmlparser.parser;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertSame;
import static org.junit.Assert.assertTrue;

import java.io.File;

import org.junit.Test;

/**
 * Tests of {@link UriHelper}.
 *
 * @author Philip Helger
 */
public final class UriHelperTest
{
  @Test
  public void testEscape ()
  {
    final String s = "http://example.org/a/b.dtd?x=1&y=2;z#frag%20";
    // nothing to escape: the same instance
    assertSame (s, UriHelper.escape (s));
    assertEquals ("", UriHelper.escape (""));
    assertEquals ("a%20b", UriHelper.escape ("a b"));
    assertEquals ("%09%0A%0D%00", UriHelper.escape ("\t\n\r\u0000"));
    assertEquals ("%7F", UriHelper.escape ("\u007F"));
    assertEquals ("%3C%3E%22%7B%7D%7C%5C%5E%60", UriHelper.escape ("<>\"{}|\\^`"));
    // non-ASCII as %HH of the UTF-8 bytes
    assertEquals ("%C3%A4", UriHelper.escape ("\u00E4"));
    assertEquals ("%C2%A0", UriHelper.escape ("\u00A0"));
    assertEquals ("%E2%82%AC", UriHelper.escape ("\u20AC"));
    assertEquals ("x%F0%9F%98%80y", UriHelper.escape ("x\uD83D\uDE00y"));
    assertEquals ("dir/my%20file%20%C3%A4.dtd", UriHelper.escape ("dir/my file \u00E4.dtd"));
  }

  @Test
  public void testResolveAbsolute ()
  {
    assertEquals ("http://example.org/x.dtd", UriHelper.resolve ("http://example.org/x.dtd", "http://other.org/doc.xml"));
    assertEquals ("http://example.org/x.dtd", UriHelper.resolve ("http://example.org/x.dtd", null));
    assertEquals ("file:/tmp/x.dtd", UriHelper.resolve ("file:/tmp/x.dtd", "http://other.org/doc.xml"));
    // escaped also when absolute
    assertEquals ("http://example.org/a%20b.dtd", UriHelper.resolve ("http://example.org/a b.dtd", null));
  }

  @Test
  public void testResolveRelative ()
  {
    final String sBase = "http://example.org/a/b/doc.xml";
    assertEquals ("http://example.org/a/b/x.dtd", UriHelper.resolve ("x.dtd", sBase));
    assertEquals ("http://example.org/a/x.dtd", UriHelper.resolve ("../x.dtd", sBase));
    assertEquals ("http://example.org/x.dtd", UriHelper.resolve ("/x.dtd", sBase));
    assertEquals ("http://example.org/a/b/sub/x.dtd", UriHelper.resolve ("./sub/x.dtd", sBase));
    assertEquals ("http://other.org/x.dtd", UriHelper.resolve ("//other.org/x.dtd", sBase));
    // fragment and query are kept
    assertEquals ("http://example.org/a/b/x.dtd#frag", UriHelper.resolve ("x.dtd#frag", sBase));
    assertEquals ("http://example.org/a/b/x.dtd?q=1", UriHelper.resolve ("x.dtd?q=1", sBase));
    // a base that is a directory
    assertEquals ("http://example.org/a/x.dtd", UriHelper.resolve ("x.dtd", "http://example.org/a/"));
  }

  @Test
  public void testResolveWithCharactersToEscape ()
  {
    // spaces and non-ASCII in the system ID and in the base
    assertEquals ("file:/tmp/x/my%20file.dtd", UriHelper.resolve ("my file.dtd", "file:/tmp/x/doc.xml"));
    assertEquals ("file:/tmp/my%20dir/x.dtd", UriHelper.resolve ("x.dtd", "file:/tmp/my dir/doc.xml"));
    assertEquals ("http://example.org/%C3%A4.dtd", UriHelper.resolve ("\u00E4.dtd", "http://example.org/doc.xml"));
  }

  @Test
  public void testResolveAsWritten ()
  {
    // the characters of the system ID are kept, the base is escaped as before
    assertEquals ("file:/tmp/x/my file.dtd", UriHelper.resolveAsWritten ("my file.dtd", "file:/tmp/x/doc.xml"));
    assertEquals ("file:/tmp/x/a\\b.jpg", UriHelper.resolveAsWritten ("a\\b.jpg", "file:/tmp/x/doc.xml"));
    assertEquals ("http://example.org/\u00E4.dtd", UriHelper.resolveAsWritten ("\u00E4.dtd", "http://example.org/doc.xml"));
    assertEquals ("file:/tmp/my%20dir/x.dtd", UriHelper.resolveAsWritten ("x.dtd", "file:/tmp/my dir/doc.xml"));
    assertEquals ("http://example.org/a/x y.dtd", UriHelper.resolveAsWritten ("../x y.dtd", "http://example.org/a/b/doc.xml"));
    // absolute: unchanged
    assertEquals ("http://example.org/a b.dtd", UriHelper.resolveAsWritten ("http://example.org/a b.dtd", null));
    // an opaque base with "!/"
    assertEquals ("jar:file:/x.jar!/a/my file.dtd", UriHelper.resolveAsWritten ("my file.dtd", "jar:file:/x.jar!/a/b.xml"));
    // the same without escaping
    assertEquals ("http://example.org/a/b/x.dtd", UriHelper.resolveAsWritten ("x.dtd", "http://example.org/a/b/doc.xml"));
  }

  @Test
  public void testResolveWithoutBase ()
  {
    // relative to the current directory
    final String sExpected = new File ("x.dtd").getAbsoluteFile ().toURI ().toString ();
    assertEquals (sExpected, UriHelper.resolve ("x.dtd", null));
    assertEquals (sExpected, UriHelper.resolve ("x.dtd", ""));
    // a relative base is relative to the current directory as well
    assertEquals (new File ("dir/x.dtd").getAbsoluteFile ().toURI ().toString (), UriHelper.resolve ("x.dtd", "dir/doc.xml"));
  }

  @Test
  public void testResolveJar ()
  {
    final String sBase = "jar:file:/lib/x.jar!/a/b/doc.xml";
    assertEquals ("jar:file:/lib/x.jar!/a/b/x.dtd", UriHelper.resolve ("x.dtd", sBase));
    assertEquals ("jar:file:/lib/x.jar!/a/x.dtd", UriHelper.resolve ("../x.dtd", sBase));
    assertEquals ("jar:file:/lib/x.jar!/x.dtd", UriHelper.resolve ("/x.dtd", sBase));
    // an opaque base without "!/": the system ID stays relative
    assertEquals ("x.dtd", UriHelper.resolve ("x.dtd", "mailto:someone@example.org"));
  }

  @Test
  public void testResolveInvalid ()
  {
    // not a URI even after escaping: returned unchanged
    assertEquals ("a%zz.dtd", UriHelper.resolve ("a%zz.dtd", "http://example.org/doc.xml"));
    assertEquals ("http://[bad/x.dtd", UriHelper.resolve ("http://[bad/x.dtd", null));
    assertEquals ("x y.dtd", UriHelper.resolve ("x y.dtd", "http://[bad/"));
  }

  @Test
  public void testGetScheme ()
  {
    assertEquals ("http", UriHelper.getScheme ("http://example.org/"));
    assertEquals ("https", UriHelper.getScheme ("HTTPS://example.org/"));
    assertEquals ("jar", UriHelper.getScheme ("jar:file:/x.jar!/a.xml"));
    assertEquals ("file", UriHelper.getScheme ("file:/tmp/x"));
    // no scheme or a Windows drive letter
    assertEquals ("file", UriHelper.getScheme ("/tmp/x"));
    assertEquals ("file", UriHelper.getScheme ("C:\\tmp\\x"));
    assertEquals ("file", UriHelper.getScheme ("c:/tmp/x"));
    assertEquals ("file", UriHelper.getScheme (":x"));
    assertEquals ("file", UriHelper.getScheme (""));
  }

  @Test
  public void testIsAccessAllowed ()
  {
    final String sHttp = "http://example.org/x.dtd";
    assertTrue (UriHelper.isAccessAllowed (sHttp, "all"));
    assertTrue (UriHelper.isAccessAllowed (sHttp, " ALL "));
    assertFalse (UriHelper.isAccessAllowed (sHttp, ""));
    assertFalse (UriHelper.isAccessAllowed (sHttp, "  "));
    assertFalse (UriHelper.isAccessAllowed (sHttp, "file"));
    assertTrue (UriHelper.isAccessAllowed (sHttp, "file,http"));
    assertTrue (UriHelper.isAccessAllowed (sHttp, "file, HTTP "));
    assertTrue (UriHelper.isAccessAllowed (sHttp, "file,all"));
    assertFalse (UriHelper.isAccessAllowed (sHttp, "https"));
    assertTrue (UriHelper.isAccessAllowed ("HTTP://example.org/", "http"));
    assertTrue (UriHelper.isAccessAllowed ("/tmp/x.dtd", "file"));
    // "jar:file:..." needs "jar"
    assertFalse (UriHelper.isAccessAllowed ("jar:file:/x.jar!/a.dtd", "file"));
    assertTrue (UriHelper.isAccessAllowed ("jar:file:/x.jar!/a.dtd", "file,jar"));
  }

  @Test
  public void testAccessRestrictionIsEnforced () throws Exception
  {
    // without resolver, a forbidden scheme is a fatal error (no connection attempt)
    final XmlParserSettings aSettings = new XmlParserSettings ().setAccessExternalDtd ("file");
    ScannerTestHelper.parseError (aSettings, "<!DOCTYPE a SYSTEM 'http://example.invalid/x.dtd'><a/>");
    ScannerTestHelper.parseError (new XmlParserSettings ().setAccessExternalDtd (""),
                                  "<!DOCTYPE a [<!ENTITY e SYSTEM 'http://example.invalid/e.xml'>]><a>&e;</a>");
    // the restriction does not apply to input provided by the entity resolver
    final XmlParserSettings aResolved = new XmlParserSettings ().setAccessExternalDtd ("")
                                                                .setEntityResolver ( (sPublicID,
                                                                                      sSystemID) -> ScannerTestHelper.source ("<!ELEMENT a ANY>"));
    assertEquals ("EOD",
                  ScannerTestHelper.tokens (aResolved, "<!DOCTYPE a SYSTEM 'http://example.invalid/x.dtd'><a/>").get (3));
  }

  @Test
  public void testRelativize ()
  {
    assertEquals ("inc.xml", UriHelper.relativize ("file:/d/inc.xml", "file:/d/main.xml"));
    assertEquals ("sub/inc.xml", UriHelper.relativize ("file:/d/sub/inc.xml", "file:/d/main.xml"));
    assertEquals ("../ents/x.xml", UriHelper.relativize ("file:/d/ents/x.xml", "file:/d/docs/main.xml"));
    assertEquals ("../../x.xml", UriHelper.relativize ("file:/x.xml", "file:/a/b/main.xml"));
    assertEquals ("main.xml", UriHelper.relativize ("file:/d/main.xml", "file:/d/main.xml"));
    assertEquals ("sub/", UriHelper.relativize ("http://h/d/sub/", "http://h/d/x.xml"));
    assertEquals ("./", UriHelper.relativize ("http://h/d/", "http://h/d/x.xml"));
    assertEquals ("x.xml?q=1#f", UriHelper.relativize ("http://h/d/x.xml?q=1#f", "http://h/d/y.xml"));
    // a colon in the first segment would be read as a scheme
    assertEquals ("./a:b.xml", UriHelper.relativize ("file:/d/a:b.xml", "file:/d/main.xml"));
    // dot segments in the base or in the URI are removed before comparing
    assertEquals ("../ents/x.xml", UriHelper.relativize ("file:/d/ents/x.xml", "file:/d/sub/../docs/main.xml"));
    assertEquals ("../ents/x.xml", UriHelper.relativize ("file:/d/docs/../ents/x.xml", "file:/d/docs/main.xml"));
    assertEquals ("x.xml", UriHelper.relativize ("file:/d/x.xml", "file:/d/./main.xml"));
    // different scheme or authority: unchanged
    assertEquals ("http://h/x.xml", UriHelper.relativize ("http://h/x.xml", "file:/d/main.xml"));
    assertEquals ("http://h2/x.xml", UriHelper.relativize ("http://h2/x.xml", "http://h/main.xml"));
    assertEquals ("file:/d/x.xml", UriHelper.relativize ("file:/d/x.xml", null));
    // the inverse of resolve
    for (final String sBase : new String [] { "file:/a/b/c.xml", "http://h/a/", "http://h/x.xml", "file:/a/x/../b/c.xml" })
      for (final String sURI : new String [] { "file:/a/b/d.xml", "file:/a/e/f.xml", "file:/g.xml", "http://h/a/b/c", "http://h/" })
        assertEquals (sURI + " vs " + sBase, sURI, UriHelper.resolve (UriHelper.relativize (sURI, sBase), sBase));
  }
}
