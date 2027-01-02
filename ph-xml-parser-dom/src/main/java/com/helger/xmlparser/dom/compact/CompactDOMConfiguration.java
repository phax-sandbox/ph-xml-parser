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
package com.helger.xmlparser.dom.compact;

import java.util.List;
import java.util.Locale;

import org.w3c.dom.DOMConfiguration;
import org.w3c.dom.DOMException;
import org.w3c.dom.DOMStringList;

import com.helger.annotation.concurrent.Immutable;

/**
 * The DOM configuration of a compact document: the DOM Level 3 defaults, which cannot be changed
 * (the document is read-only, so normalizeDocument has nothing to apply them to).
 *
 * @author Philip Helger
 */
@Immutable
final class CompactDOMConfiguration implements DOMConfiguration
{
  static final CompactDOMConfiguration INSTANCE = new CompactDOMConfiguration ();

  private static final List <String> PARAMETERS = List.of ("canonical-form",
                                                           "cdata-sections",
                                                           "check-character-normalization",
                                                           "comments",
                                                           "datatype-normalization",
                                                           "element-content-whitespace",
                                                           "entities",
                                                           "error-handler",
                                                           "infoset",
                                                           "namespaces",
                                                           "namespace-declarations",
                                                           "normalize-characters",
                                                           "split-cdata-sections",
                                                           "validate",
                                                           "validate-if-schema",
                                                           "well-formed");
  private static final List <String> TRUE_BY_DEFAULT = List.of ("cdata-sections",
                                                                "comments",
                                                                "element-content-whitespace",
                                                                "entities",
                                                                "namespaces",
                                                                "namespace-declarations",
                                                                "split-cdata-sections",
                                                                "well-formed");

  private CompactDOMConfiguration ()
  {}

  /**
   * Get the parameter name in lower case, as DOM parameter names are case-insensitive.
   *
   * @param sName
   *        The parameter name. May be <code>null</code>.
   * @return The lower case name of a known parameter.
   * @throws DOMException
   *         NOT_FOUND_ERR if the name is no known parameter
   */
  private static String _getKnownName (final String sName) throws DOMException
  {
    final String sLower = sName == null ? "" : sName.toLowerCase (Locale.ROOT);
    if (!PARAMETERS.contains (sLower))
      throw new DOMException (DOMException.NOT_FOUND_ERR, "Unknown parameter '" + sName + "'");
    return sLower;
  }

  public void setParameter (final String sName, final Object aValue) throws DOMException
  {
    // DOM Level 3 Core: NOT_FOUND_ERR for an unknown name, NOT_SUPPORTED_ERR for a known one
    _getKnownName (sName);
    throw new DOMException (DOMException.NOT_SUPPORTED_ERR, "The configuration of a compact document is fixed");
  }

  public Object getParameter (final String sName) throws DOMException
  {
    final String sLower = _getKnownName (sName);
    if (sLower.equals ("error-handler"))
      return null;
    return Boolean.valueOf (TRUE_BY_DEFAULT.contains (sLower));
  }

  public boolean canSetParameter (final String sName, final Object aValue)
  {
    return false;
  }

  public DOMStringList getParameterNames ()
  {
    return new DOMStringList ()
    {
      public String item (final int nIndex)
      {
        return nIndex >= 0 && nIndex < PARAMETERS.size () ? PARAMETERS.get (nIndex) : null;
      }

      public int getLength ()
      {
        return PARAMETERS.size ();
      }

      public boolean contains (final String s)
      {
        return PARAMETERS.contains (s);
      }
    };
  }
}
