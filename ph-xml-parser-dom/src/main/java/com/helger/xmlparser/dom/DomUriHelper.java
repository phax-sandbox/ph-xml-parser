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
package com.helger.xmlparser.dom;

import java.net.URI;
import java.net.URISyntaxException;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.parser.UriHelper;

/**
 * URI helpers for the base URI computation (xml:base), shared by both DOM flavours. Internal API.
 *
 * @author Philip Helger
 */
@Immutable
public final class DomUriHelper
{
  private DomUriHelper ()
  {}

  public static boolean isAbsolute (@NonNull final String sURI)
  {
    try
    {
      return new URI (sURI).isAbsolute ();
    }
    catch (final URISyntaxException ex)
    {
      return false;
    }
  }

  /**
   * @param sBase
   *        The base URI. May be <code>null</code>.
   * @param sRelative
   *        The relative URI reference. May not be <code>null</code>.
   * @return The resolved URI, or the relative one if it cannot be resolved.
   */
  @NonNull
  public static String resolve (@Nullable final String sBase, @NonNull final String sRelative)
  {
    if (sBase == null)
      return sRelative;

    if (isAbsolute (sBase))
    {
      // RFC 3986 like the system IDs of the parser; java.net.URI resolves by RFC 2396 (empty and
      // query-only references, ".." above the root)
      return UriHelper.resolve (sRelative, sBase);
    }

    // a relative base: UriHelper would resolve against the current directory, which a DOM must
    // not depend on, so the result stays relative
    try
    {
      return new URI (sBase).resolve (new URI (sRelative)).toString ();
    }
    catch (final URISyntaxException | IllegalArgumentException ex)
    {
      return sRelative;
    }
  }
}
