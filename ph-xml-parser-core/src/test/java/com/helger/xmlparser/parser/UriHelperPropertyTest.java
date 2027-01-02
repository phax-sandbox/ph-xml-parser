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
import static org.junit.Assert.assertTrue;

import java.nio.charset.StandardCharsets;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;

import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;

/**
 * Property based tests of {@link UriHelper#resolve(String, String)}, of
 * {@link UriHelper#resolveAsWritten(String, String)} against it and of
 * {@link UriHelper#relativize(String, String)} as its inverse. The reference is written from
 * the specifications, not from <code>java.net.URI</code> (which <code>UriHelper</code> uses): the
 * system identifier and the base are first escaped as XML 1.0 section 4.2.2 describes (every
 * disallowed character as %HH of its UTF-8 bytes), then the reference is resolved with the
 * algorithm of RFC 3986 section 5.2 (5.2.2 transform references, 5.2.3 merge paths, 5.2.4 remove
 * dot segments, 5.3 component recomposition).
 * <p>
 * The cases where <code>java.net.URI</code> (RFC 2396) differs from RFC 3986 (an empty reference, a
 * reference consisting of a query only, ".." segments above the root, dot segments in absolute-path
 * and network-path references, an empty authority as in "file:///a") are covered by the second
 * property, which uses all kinds of references and bases.
 *
 * @author Philip Helger
 */
public final class UriHelperPropertyTest
{
  /** The parsed components of a URI reference (RFC 3986 appendix B) */
  private static final class Components
  {
    private final String m_sScheme;
    private final String m_sAuthority;
    private final String m_sPath;
    private final String m_sQuery;
    private final String m_sFragment;

    Components (@Nullable final String sScheme,
                @Nullable final String sAuthority,
                @NonNull final String sPath,
                @Nullable final String sQuery,
                @Nullable final String sFragment)
    {
      m_sScheme = sScheme;
      m_sAuthority = sAuthority;
      m_sPath = sPath;
      m_sQuery = sQuery;
      m_sFragment = sFragment;
    }
  }

  /** A pair of system identifier and base URI */
  private static final class UriSample
  {
    private final String m_sReference;
    private final String m_sBase;

    UriSample (@NonNull final String sReference, @NonNull final String sBase)
    {
      m_sReference = sReference;
      m_sBase = sBase;
    }

    @Override
    public String toString ()
    {
      return "'" + m_sReference + "' against '" + m_sBase + "'";
    }
  }

  /** The regular expression of RFC 3986 appendix B */
  private static final Pattern URI_REGEX = Pattern.compile ("^(([^:/?#]+):)?(//([^/?#]*))?([^?#]*)(\\?([^#]*))?(#(.*))?");

  /** Path segment names; some need escaping per XML 1.0 section 4.2.2 */
  private static final String [] SEGMENTS = { "a", "b", "g", "x.xml", "d;p", "a b", "é", "c{1}", "%41", "~u", "" };
  private static final String [] HOSTS = { "a", "example.org", "h:8080", "u@h" };
  private static final String HEX = "0123456789ABCDEF";
  private static final String [] LAST_SEGMENTS = { "g", "", ".", "x/..", ".." };
  private static final String [] LAST_SEGMENTS_NO_PARENT = { "g", "", ".", "x/.." };

  @NonNull
  private static String _escape (@NonNull final String s)
  {
    final StringBuilder aSB = new StringBuilder ();
    for (int i = 0; i < s.length (); i = s.offsetByCodePoints (i, 1))
    {
      final int nCP = s.codePointAt (i);
      final boolean bDisallowed = nCP <= 0x20 || nCP >= 0x7F || "<>\"{}|\\^`".indexOf (nCP) >= 0;
      if (bDisallowed)
      {
        for (final byte b : new String (Character.toChars (nCP)).getBytes (StandardCharsets.UTF_8))
          aSB.append ('%').append (HEX.charAt ((b >> 4) & 0xf)).append (HEX.charAt (b & 0xf));
      }
      else
        aSB.appendCodePoint (nCP);
    }
    return aSB.toString ();
  }

  @NonNull
  private static Components _parse (@NonNull final String sURI)
  {
    final Matcher aMatcher = URI_REGEX.matcher (sURI);
    assertTrue (aMatcher.matches ());
    return new Components (aMatcher.group (2), aMatcher.group (4), aMatcher.group (5), aMatcher.group (7), aMatcher.group (9));
  }

  /**
   * RFC 3986 section 5.2.4
   */
  @NonNull
  private static String _removeDotSegments (@NonNull final String sPath)
  {
    String sIn = sPath;
    final StringBuilder aOut = new StringBuilder ();
    while (!sIn.isEmpty ())
    {
      if (sIn.startsWith ("../"))
        sIn = sIn.substring (3);
      else
        if (sIn.startsWith ("./"))
          sIn = sIn.substring (2);
        else
          if (sIn.startsWith ("/./"))
            sIn = sIn.substring (2);
          else
            if (sIn.equals ("/."))
              sIn = "/";
            else
              if (sIn.startsWith ("/../") || sIn.equals ("/.."))
              {
                sIn = sIn.equals ("/..") ? "/" : sIn.substring (3);
                final int nLast = aOut.lastIndexOf ("/");
                aOut.setLength (Math.max (nLast, 0));
              }
              else
                if (sIn.equals (".") || sIn.equals (".."))
                  sIn = "";
                else
                {
                  final int nNext = sIn.indexOf ('/', sIn.startsWith ("/") ? 1 : 0);
                  final int nEnd = nNext < 0 ? sIn.length () : nNext;
                  aOut.append (sIn, 0, nEnd);
                  sIn = sIn.substring (nEnd);
                }
    }
    return aOut.toString ();
  }

  /**
   * RFC 3986 section 5.2.3
   */
  @NonNull
  private static String _merge (@NonNull final Components aBase, @NonNull final String sRefPath)
  {
    if (aBase.m_sAuthority != null && aBase.m_sPath.isEmpty ())
      return "/" + sRefPath;
    final int nLast = aBase.m_sPath.lastIndexOf ('/');
    return aBase.m_sPath.substring (0, nLast + 1) + sRefPath;
  }

  /**
   * RFC 3986 section 5.2.2 (strict) and 5.3
   */
  @NonNull
  private static String _resolveRfc3986 (@NonNull final String sRef, @NonNull final String sBase)
  {
    final Components aR = _parse (sRef);
    final Components aBase = _parse (sBase);
    final String sScheme;
    final String sAuthority;
    final String sPath;
    final String sQuery;
    if (aR.m_sScheme != null)
    {
      sScheme = aR.m_sScheme;
      sAuthority = aR.m_sAuthority;
      sPath = _removeDotSegments (aR.m_sPath);
      sQuery = aR.m_sQuery;
    }
    else
    {
      if (aR.m_sAuthority != null)
      {
        sAuthority = aR.m_sAuthority;
        sPath = _removeDotSegments (aR.m_sPath);
        sQuery = aR.m_sQuery;
      }
      else
      {
        if (aR.m_sPath.isEmpty ())
        {
          sPath = aBase.m_sPath;
          sQuery = aR.m_sQuery != null ? aR.m_sQuery : aBase.m_sQuery;
        }
        else
        {
          if (aR.m_sPath.startsWith ("/"))
            sPath = _removeDotSegments (aR.m_sPath);
          else
            sPath = _removeDotSegments (_merge (aBase, aR.m_sPath));
          sQuery = aR.m_sQuery;
        }
        sAuthority = aBase.m_sAuthority;
      }
      sScheme = aBase.m_sScheme;
    }
    final StringBuilder aSB = new StringBuilder ();
    if (sScheme != null)
      aSB.append (sScheme).append (':');
    if (sAuthority != null)
      aSB.append ("//").append (sAuthority);
    aSB.append (sPath);
    if (sQuery != null)
      aSB.append ('?').append (sQuery);
    if (aR.m_sFragment != null)
      aSB.append ('#').append (aR.m_sFragment);
    return aSB.toString ();
  }

  @NonNull
  private static String _segments (@NonNull final ChoiceSequence aCS, final int nMin, final int nMax)
  {
    return String.join ("/", Generators.lists (Generators.of (SEGMENTS), nMin, nMax).generate (aCS));
  }

  @NonNull
  private static String _queryAndFragment (@NonNull final ChoiceSequence aCS)
  {
    final StringBuilder aSB = new StringBuilder ();
    if (Generators.booleans ().generate (aCS).booleanValue ())
      aSB.append ("?q=").append (Generators.of (SEGMENTS).generate (aCS));
    if (Generators.booleans ().generate (aCS).booleanValue ())
      aSB.append ('#').append (Generators.of (SEGMENTS).generate (aCS));
    return aSB.toString ();
  }

  /**
   * @return A hierarchical base URI: "http" with authority or "file" without; the path has
   *         <code>nDirs</code> directory segments
   */
  @NonNull
  private static String _base (@NonNull final ChoiceSequence aCS, final int nDirs, final boolean bDotSegments)
  {
    final StringBuilder aSB = new StringBuilder ();
    final boolean bHttp = Generators.booleans ().generate (aCS).booleanValue ();
    aSB.append (bHttp ? "http://" + Generators.of (HOSTS).generate (aCS) : "file:");
    if (nDirs > 0 || !bHttp || Generators.booleans ().generate (aCS).booleanValue ())
    {
      aSB.append ('/');
      for (int i = 0; i < nDirs; i++)
      {
        final String sSeg = bDotSegments && Generators.ints (0, 3).generate (aCS).intValue () == 0 ? Generators.of (".",
                                                                                                                  "..")
                                                                                                              .generate (aCS)
                                                                                                    : "d" + i;
        aSB.append (sSeg).append ('/');
      }
      // the last segment may be empty (base is a "directory")
      aSB.append (Generators.of ("doc.xml", "d;p", "").generate (aCS));
    }
    if (Generators.ints (0, 3).generate (aCS).intValue () == 0)
      aSB.append ("?q");
    return aSB.toString ();
  }

  /**
   * References that <code>java.net.URI</code> resolves as RFC 3986 does: no empty and no
   * query-only reference, no ".." above the root of the base, no dot segments in absolute paths.
   */
  @NonNull
  private static UriSample _safeSample (@NonNull final ChoiceSequence aCS)
  {
    final int nDirs = Generators.ints (0, 4).generate (aCS).intValue ();
    final String sBase = _base (aCS, nDirs, false);
    final String sRef;
    switch (Generators.ints (0, 4).generate (aCS).intValue ())
    {
      case 0:
      {
        // relative path: up to nDirs times "../", directory segments with inner "./" and "x/../",
        // then the last segment; ".." at the end only if there is a directory left to remove, so
        // that the path never goes above the root
        final StringBuilder aSB = new StringBuilder ();
        final int nUp = Generators.ints (0, nDirs).generate (aCS).intValue ();
        for (int i = 0; i < nUp; i++)
          aSB.append ("../");
        int nDepth = nDirs - nUp;
        for (final String sPart : Generators.lists (Generators.of ("g/", "a b/", "\u00e9/", "./", "x/../", "d;p/"), 1, 5)
                                            .generate (aCS))
        {
          aSB.append (sPart);
          if (!sPart.equals ("./") && !sPart.equals ("x/../"))
            nDepth++;
        }
        aSB.append (Generators.of (nDepth > 0 ? LAST_SEGMENTS : LAST_SEGMENTS_NO_PARENT).generate (aCS));
        sRef = aSB.toString () + _queryAndFragment (aCS);
        break;
      }
      case 1:
        sRef = "#" + Generators.of (SEGMENTS).generate (aCS);
        break;
      case 2:
        // the first segment is not empty, "//" would start an authority
        sRef = "/" + Generators.of ("a", "x.xml", "a b").generate (aCS) + "/" + _segments (aCS, 0, 3) + _queryAndFragment (aCS);
        break;
      case 3:
        sRef = "//" + Generators.of (HOSTS).generate (aCS) + "/" + _segments (aCS, 0, 3) + _queryAndFragment (aCS);
        break;
      default:
        sRef = Generators.of ("urn:x:y", "http://z/p/q", "ftp://f/a b").generate (aCS) + _queryAndFragment (aCS);
        break;
    }
    return new UriSample (sRef, sBase);
  }

  /** All kinds of references, including those where java.net.URI deviates from RFC 3986 */
  @NonNull
  private static UriSample _anySample (@NonNull final ChoiceSequence aCS)
  {
    final int nDirs = Generators.ints (0, 3).generate (aCS).intValue ();
    final String sBase = _base (aCS, nDirs, true);
    final StringBuilder aSB = new StringBuilder ();
    if (Generators.ints (0, 3).generate (aCS).intValue () == 0)
      aSB.append (Generators.of ("/", "//h/").generate (aCS));
    for (final String sPart : Generators.lists (Generators.of ("g/", "../", "./", "x"), 0, 6).generate (aCS))
      aSB.append (sPart);
    aSB.append (Generators.of ("", ".", "..").generate (aCS));
    return new UriSample (aSB.toString () + _queryAndFragment (aCS), sBase);
  }

  @Test
  public void testResolveAsRfc3986 ()
  {
    new PropertyChecker ().setTries (2000).forAll (UriHelperPropertyTest::_safeSample, aSample -> {
      final String sExpected = _resolveRfc3986 (_escape (aSample.m_sReference), _escape (aSample.m_sBase));
      assertEquals (sExpected, UriHelper.resolve (aSample.m_sReference, aSample.m_sBase));
    });
  }

  @Test
  public void testResolveAsRfc3986AllReferences ()
  {
    new PropertyChecker ().setTries (2000).forAll (UriHelperPropertyTest::_anySample, aSample -> {
      final String sExpected = _resolveRfc3986 (_escape (aSample.m_sReference), _escape (aSample.m_sBase));
      assertEquals (sExpected, UriHelper.resolve (aSample.m_sReference, aSample.m_sBase));
    });
  }

  @Test
  public void testResolveIsTheEscapedFormAsWritten ()
  {
    // XML 1.0 section 4.2.2: the escaping only affects how the resource is retrieved
    new PropertyChecker ().setTries (2000).forAll (UriHelperPropertyTest::_anySample, aSample -> {
      assertEquals (aSample.toString (),
                    UriHelper.resolve (aSample.m_sReference, aSample.m_sBase),
                    _escape (UriHelper.resolveAsWritten (aSample.m_sReference, aSample.m_sBase)));
    });
  }

  @Test
  public void testRelativizeIsInverseOfResolve ()
  {
    final IGenerator <String> aPaths = Generators.lists (Generators.of ("a", "b", "c", "d"), 1, 5)
                                                 .map (a -> "http://h/" + String.join ("/", a));
    new PropertyChecker ().forAll (aPaths, aPaths, Generators.of ("", "?q", "#f", "?q#f"), (sPath, sBase, sSuffix) -> {
      final String sURI = sPath + sSuffix;
      final String sRelative = UriHelper.relativize (sURI, sBase);
      assertEquals (sRelative, sURI, UriHelper.resolve (sRelative, sBase));
    });
  }
}
