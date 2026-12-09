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
  private UriHelper ()
  {}

  /**
   * Escapes the characters a URI may not contain (XML 1.0 4.2.2): everything outside the ASCII
   * range, space, control characters and the characters <code>&lt;&gt;"{}|\^`</code> are written
   * as %HH of their UTF-8 bytes.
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
   * Resolves a system identifier against a base URI.
   *
   * @param sSystemID
   *        The system identifier as written. May not be <code>null</code>.
   * @param sBaseURI
   *        The base URI. May be <code>null</code>.
   * @return The absolute URI if it can be determined, otherwise the system ID unchanged.
   */
  @NonNull
  public static String resolve (@NonNull final String sSystemID, @Nullable final String sBaseURI)
  {
    final String sEscaped = escape (sSystemID);
    try
    {
      final URI aRef = new URI (sEscaped);
      if (aRef.isAbsolute ())
        return sEscaped;
      if (sBaseURI == null || sBaseURI.isEmpty ())
      {
        // relative to the current directory
        final URI aCwd = new File (".").getAbsoluteFile ().toURI ();
        return aCwd.resolve (aRef).toString ();
      }
      URI aBase = new URI (escape (sBaseURI));
      if (!aBase.isAbsolute ())
        aBase = new File (".").getAbsoluteFile ().toURI ().resolve (aBase);
      if (aBase.isOpaque ())
      {
        // e.g. "jar:file:/x.jar!/a/b.xml" - resolve on the part after the scheme
        final String sScheme = aBase.getScheme ();
        final String sRest = aBase.getSchemeSpecificPart ();
        final int nSep = sRest.lastIndexOf ("!/");
        if (nSep >= 0)
        {
          final URI aInner = new URI ("file:" + sRest.substring (nSep + 1));
          final String sResolved = aInner.resolve (aRef).getPath ();
          return sScheme + ":" + sRest.substring (0, nSep + 1) + sResolved;
        }
        return sEscaped;
      }
      return aBase.resolve (aRef).toString ();
    }
    catch (final URISyntaxException | IllegalArgumentException ex)
    {
      return sSystemID;
    }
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
      return true;
    if (sTrimmed.isEmpty ())
      return false;
    final String sScheme = getScheme (sURI);
    for (final String sPart : sTrimmed.split (","))
    {
      final String sAllowed = sPart.trim ().toLowerCase (Locale.ROOT);
      if (sAllowed.equals ("all") || sAllowed.equals (sScheme))
        return true;
      // "jar:file:..." needs "jar"
    }
    return false;
  }
}
