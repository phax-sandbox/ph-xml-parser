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

import java.io.File;
import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;

/**
 * Resolution of system identifiers against base URIs. System identifiers are URI references, but
 * documents often contain characters that must be escaped (spaces, non-ASCII), which are escaped
 * here as XML 1.0 section 4.2.2 describes.
 *
 * @author Philip Helger
 */
@Immutable
public final class UriHelper
{
  /** RFC 3986 appendix B */
  private static final Pattern URI_REFERENCE = Pattern.compile ("^(([^:/?#]+):)?(//([^/?#]*))?([^?#]*)(\\?([^#]*))?(#(.*))?$",
                                                                Pattern.DOTALL);

  private UriHelper ()
  {}

  /**
   * Escapes the characters a URI may not contain (XML 1.0 4.2.2): everything outside the ASCII
   * range, space, control characters and the characters <code>&lt;&gt;"{}|\^`</code> are written as
   * %HH of their UTF-8 bytes.
   *
   * @param s
   *        The system identifier
   * @return The escaped form
   */
  @NonNull
  public static String escape (@NonNull final String s)
  {
    StringBuilder aSB = null;
    for (int i = 0; i < s.length (); i++)
    {
      final char c = s.charAt (i);
      final boolean bEscape = c <= 0x20 || c >= 0x7F || "<>\"{}|\\^`".indexOf (c) >= 0;
      if (bEscape)
      {
        if (aSB == null)
        {
          aSB = new StringBuilder (s.length () + 16);
          aSB.append (s, 0, i);
        }
        final int nCP = s.codePointAt (i);
        if (Character.isSupplementaryCodePoint (nCP))
          i++;
        for (final byte b : new String (Character.toChars (nCP)).getBytes (StandardCharsets.UTF_8))
        {
          aSB.append ('%');
          aSB.append ("0123456789ABCDEF".charAt ((b >> 4) & 0xF));
          aSB.append ("0123456789ABCDEF".charAt (b & 0xF));
        }
      }
      else
        if (aSB != null)
          aSB.append (c);
    }
    return aSB == null ? s : aSB.toString ();
  }

  /**
   * The components of a URI reference (RFC 3986 appendix B); absent components are
   * <code>null</code>
   */
  @Immutable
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

    @NonNull
    static Components parse (@NonNull final String s)
    {
      final Matcher aMatcher = URI_REFERENCE.matcher (s);
      // the pattern matches every string
      aMatcher.matches ();
      return new Components (aMatcher.group (2),
                             aMatcher.group (4),
                             aMatcher.group (5),
                             aMatcher.group (7),
                             aMatcher.group (9));
    }

    /**
     * @return The recomposed reference (RFC 3986 section 5.3)
     */
    @NonNull
    String getAsString ()
    {
      final StringBuilder aSB = new StringBuilder ();
      if (m_sScheme != null)
        aSB.append (m_sScheme).append (':');
      if (m_sAuthority != null)
        aSB.append ("//").append (m_sAuthority);
      aSB.append (m_sPath);
      if (m_sQuery != null)
        aSB.append ('?').append (m_sQuery);
      if (m_sFragment != null)
        aSB.append ('#').append (m_sFragment);
      return aSB.toString ();
    }
  }

  /**
   * Removes the "." and ".." segments of a path (RFC 3986 section 5.2.4).
   */
  @NonNull
  private static String _removeDotSegments (@NonNull final String sPath)
  {
    String sIn = sPath;
    final StringBuilder aOut = new StringBuilder (sPath.length ());
    // the branches are the steps 2A to 2E of the RFC's algorithm, in that order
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
                sIn = sIn.length () == 3 ? "/" : sIn.substring (3);
                final int nLast = aOut.lastIndexOf ("/");
                aOut.setLength (nLast < 0 ? 0 : nLast);
              }
              else
                if (sIn.equals (".") || sIn.equals (".."))
                  sIn = "";
                else
                {
                  // move the first segment (with its leading "/", if any) to the output
                  final int nNext = sIn.indexOf ('/', 1);
                  final int nEnd = nNext < 0 ? sIn.length () : nNext;
                  aOut.append (sIn, 0, nEnd);
                  sIn = sIn.substring (nEnd);
                }
    }
    return aOut.toString ();
  }

  /**
   * Resolves a reference against an absolute base (RFC 3986 section 5.2.2, with the merge of
   * section 5.2.3).
   */
  @NonNull
  private static Components _resolve (@NonNull final Components aRef, @NonNull final Components aBase)
  {
    if (aRef.m_sScheme != null)
      return new Components (aRef.m_sScheme,
                             aRef.m_sAuthority,
                             _removeDotSegments (aRef.m_sPath),
                             aRef.m_sQuery,
                             aRef.m_sFragment);

    if (aRef.m_sAuthority != null)
      return new Components (aBase.m_sScheme,
                             aRef.m_sAuthority,
                             _removeDotSegments (aRef.m_sPath),
                             aRef.m_sQuery,
                             aRef.m_sFragment);

    final String sPath;
    final String sQuery;
    if (aRef.m_sPath.isEmpty ())
    {
      sPath = aBase.m_sPath;
      sQuery = aRef.m_sQuery != null ? aRef.m_sQuery : aBase.m_sQuery;
    }
    else
    {
      if (aRef.m_sPath.startsWith ("/"))
        sPath = _removeDotSegments (aRef.m_sPath);
      else
      {
        final String sMerged;
        if (aBase.m_sAuthority != null && aBase.m_sPath.isEmpty ())
          sMerged = "/" + aRef.m_sPath;
        else
          sMerged = aBase.m_sPath.substring (0, aBase.m_sPath.lastIndexOf ('/') + 1) + aRef.m_sPath;
        sPath = _removeDotSegments (sMerged);
      }
      sQuery = aRef.m_sQuery;
    }
    return new Components (aBase.m_sScheme, aBase.m_sAuthority, sPath, sQuery, aRef.m_sFragment);
  }

  /**
   * Resolves a system identifier against a base URI as RFC 3986 section 5.2 describes. The base is
   * escaped as XML 1.0 section 4.2.2 describes, the system identifier only if requested. Without a
   * base, or with a relative base, the current directory is the base. A "jar:" style base
   * ("jar:file:/x.jar!/a/b.xml") is resolved on the path after "!/".
   *
   * @param sSystemID
   *        The system identifier as written. May not be <code>null</code>.
   * @param sBaseURI
   *        The base URI. May be <code>null</code>.
   * @param bEscapeReference
   *        <code>true</code> to escape the characters of the system identifier, <code>false</code>
   *        to keep them as written
   * @return The absolute URI if it can be determined, otherwise the system ID unchanged (if it is
   *         no URI reference even after escaping) or as the reference (if the base is opaque).
   */
  @NonNull
  private static String _resolve (@NonNull final String sSystemID,
                                  @Nullable final String sBaseURI,
                                  final boolean bEscapeReference)
  {
    final String sEscaped = escape (sSystemID);
    final String sRef = bEscapeReference ? sEscaped : sSystemID;
    try
    {
      // syntax check only: java.net.URI resolves by RFC 2396, which differs from RFC 3986 (empty
      // and query-only references, ".." above the root)
      final URI aRef = new URI (sEscaped);
      if (aRef.isAbsolute ())
        return sRef;
      final Components aCwd = Components.parse (new File (".").getAbsoluteFile ().toURI ().toString ());
      Components aBase;
      if (sBaseURI == null || sBaseURI.isEmpty ())
        aBase = aCwd;
      else
      {
        final String sEscapedBase = escape (sBaseURI);
        // syntax check only
        new URI (sEscapedBase);
        aBase = Components.parse (sEscapedBase);
        if (aBase.m_sScheme == null)
          aBase = _resolve (aBase, aCwd);
      }
      if (aBase.m_sAuthority == null && !aBase.m_sPath.startsWith ("/"))
      {
        // an opaque base, e.g. "jar:file:/x.jar!/a/b.xml": resolve on the part after "!"
        final int nSep = aBase.m_sPath.lastIndexOf ("!/");
        if (nSep < 0)
          return sRef;
        final Components aInner = new Components ("file",
                                                  null,
                                                  aBase.m_sPath.substring (nSep + 1),
                                                  aBase.m_sQuery,
                                                  null);
        final Components aResolved = _resolve (Components.parse (sRef), aInner);
        return aBase.m_sScheme +
               ":" +
               aBase.m_sPath.substring (0, nSep + 1) +
               new Components (null, null, aResolved.m_sPath, aResolved.m_sQuery, aResolved.m_sFragment).getAsString ();
      }
      return _resolve (Components.parse (sRef), aBase).getAsString ();
    }
    catch (final URISyntaxException ex)
    {
      return sSystemID;
    }
  }

  /**
   * Resolves a system identifier against a base URI as RFC 3986 section 5.2 describes, after
   * escaping both as XML 1.0 section 4.2.2 describes. Without a base, or with a relative base, the
   * current directory is the base. A "jar:" style base ("jar:file:/x.jar!/a/b.xml") is resolved on
   * the path after "!/". This is the form to retrieve the resource with.
   *
   * @param sSystemID
   *        The system identifier as written. May not be <code>null</code>.
   * @param sBaseURI
   *        The base URI. May be <code>null</code>.
   * @return The absolute URI if it can be determined, otherwise the system ID unchanged (if it is
   *         no URI reference even after escaping) or escaped (if the base is opaque).
   * @see #resolveAsWritten(String, String)
   */
  @NonNull
  public static String resolve (@NonNull final String sSystemID, @Nullable final String sBaseURI)
  {
    return _resolve (sSystemID, sBaseURI, true);
  }

  /**
   * Resolves a system identifier against a base URI as {@link #resolve(String, String)} does, but
   * keeps the characters of the system identifier as written: XML 1.0 section 4.2.2 asks for the
   * escaping only to retrieve the resource, so this is the form reported to applications, e.g. for
   * unparsed entities. (The JDK parser reports a system identifier that is no URI reference, with a
   * backslash or non-ASCII characters, relative instead.)
   *
   * @param sSystemID
   *        The system identifier as written. May not be <code>null</code>.
   * @param sBaseURI
   *        The base URI. May be <code>null</code>.
   * @return The absolute URI if it can be determined, otherwise the system ID unchanged.
   * @since 0.9.1
   */
  @NonNull
  public static String resolveAsWritten (@NonNull final String sSystemID, @Nullable final String sBaseURI)
  {
    return _resolve (sSystemID, sBaseURI, false);
  }

  private static int _firstSlash (@NonNull final CharSequence s)
  {
    for (int i = 0; i < s.length (); i++)
      if (s.charAt (i) == '/')
        return i;
    return s.length ();
  }

  /**
   * Makes an absolute URI relative to a base URI, as far as both share scheme and authority and
   * have hierarchical paths: the inverse of {@link #resolve(String, String)} (XInclude uses it for
   * the xml:base fix-up).
   *
   * @param sURI
   *        The absolute URI. May not be <code>null</code>.
   * @param sBaseURI
   *        The base URI. May be <code>null</code>.
   * @return A relative reference that resolves against the base to the URI, or the URI unchanged if
   *         there is none
   */
  @NonNull
  public static String relativize (@NonNull final String sURI, @Nullable final String sBaseURI)
  {
    if (sBaseURI == null)
      return sURI;
    final Components aURI = Components.parse (sURI);
    final Components aBase = Components.parse (sBaseURI);
    if (aURI.m_sScheme == null ||
        aBase.m_sScheme == null ||
        !aURI.m_sScheme.equalsIgnoreCase (aBase.m_sScheme) ||
        !Objects.equals (aURI.m_sAuthority, aBase.m_sAuthority) ||
        !aURI.m_sPath.startsWith ("/") ||
        !aBase.m_sPath.startsWith ("/"))
      return sURI;
    // compare the paths without dot segments, as resolve produces them: a base such as
    // file:/a/b/../c/x.xml must give the same result as file:/a/c/x.xml
    final String [] aSegs = StringSplitHelper.getExploded ('/', _removeDotSegments (aURI.m_sPath));
    // the last segment of the base is its file name; only the directories before it count
    final String [] aBaseSegs = StringSplitHelper.getExploded ('/', _removeDotSegments (aBase.m_sPath));
    final int nDirs = aSegs.length - 1;
    final int nBaseDirs = aBaseSegs.length - 1;
    int nCommon = 0;
    while (nCommon < nDirs && nCommon < nBaseDirs && aSegs[nCommon].equals (aBaseSegs[nCommon]))
      nCommon++;
    final StringBuilder aSB = new StringBuilder ();
    for (int i = nCommon; i < nBaseDirs; i++)
      aSB.append ("../");
    for (int i = nCommon; i < aSegs.length; i++)
    {
      if (i > nCommon)
        aSB.append ('/');
      aSB.append (aSegs[i]);
    }
    // an empty reference would mean the base document itself, a colon in the first segment a scheme
    if (aSB.isEmpty () || (aSB.charAt (0) != '.' && aSB.indexOf (":") >= 0 && aSB.indexOf (":") < _firstSlash (aSB)))
      aSB.insert (0, "./");
    if (aURI.m_sQuery != null)
      aSB.append ('?').append (aURI.m_sQuery);
    if (aURI.m_sFragment != null)
      aSB.append ('#').append (aURI.m_sFragment);
    return aSB.toString ();
  }

  /**
   * @param sURI
   *        An absolute URI
   * @return The scheme in lower case, or "file" if there is none.
   */
  @NonNull
  public static String getScheme (@NonNull final String sURI)
  {
    final int nColon = sURI.indexOf (':');
    // no scheme, or a single letter before the colon: a Windows drive ("C:/..."), not a scheme
    if (nColon <= 1)
      return "file";
    return sURI.substring (0, nColon).toLowerCase (Locale.ROOT);
  }

  /**
   * Checks the scheme of a URI against an access list in the form of
   * {@link javax.xml.XMLConstants#ACCESS_EXTERNAL_DTD}.
   *
   * @param sURI
   *        The absolute URI
   * @param sAccess
   *        "all", "" or a comma separated list of schemes
   * @return <code>true</code> if access is allowed
   */
  public static boolean isAccessAllowed (@NonNull final String sURI, @NonNull final String sAccess)
  {
    final String sTrimmed = sAccess.trim ();
    if (sTrimmed.equalsIgnoreCase ("all"))
    {
      // All access is allowed
      return true;
    }

    if (sTrimmed.isEmpty ())
    {
      // Empty means nothing is allowed
      return false;
    }

    final String sScheme = getScheme (sURI);
    for (final String sPart : StringSplitHelper.getExploded (',', sTrimmed))
    {
      final String sAllowed = sPart.trim ().toLowerCase (Locale.ROOT);
      if (sAllowed.equals ("all") || sAllowed.equals (sScheme))
        return true;
      // "jar:file:..." needs "jar"
    }
    return false;
  }
}
