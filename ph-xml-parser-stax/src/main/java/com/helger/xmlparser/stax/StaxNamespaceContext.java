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
package com.helger.xmlparser.stax;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.namespace.NamespaceContext;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.parser.XmlScanner;

/**
 * An immutable snapshot of the namespace bindings in scope, as {@link NamespaceContext}. Like the
 * JDK, an unbound prefix (also the default namespace when it is not declared) gives
 * <code>null</code>; xml and xmlns are always bound.
 *
 * @author Philip Helger
 */
@Immutable
public final class StaxNamespaceContext implements NamespaceContext
{
  /** A context without any binding (besides xml and xmlns) */
  public static final StaxNamespaceContext EMPTY = new StaxNamespaceContext (new String [0], new String [0]);

  // in the order of declaration: a later binding of the same prefix hides an earlier one
  private final String [] m_aPrefixes;
  private final String [] m_aURIs;

  private StaxNamespaceContext (@NonNull final String [] aPrefixes, @NonNull final String [] aURIs)
  {
    m_aPrefixes = aPrefixes;
    m_aURIs = aURIs;
  }

  /**
   * @param aScanner
   *        The scanner, positioned on an element token. May not be <code>null</code>.
   * @return A snapshot of the bindings in scope of the scanner
   */
  @NonNull
  public static StaxNamespaceContext of (@NonNull final XmlScanner aScanner)
  {
    final int nCount = aScanner.getNamespaceBindingCount ();
    if (nCount == 0)
      return EMPTY;
    final String [] aPrefixes = new String [nCount];
    final String [] aURIs = new String [nCount];
    for (int i = 0; i < nCount; i++)
    {
      aPrefixes[i] = aScanner.getNamespaceBindingPrefix (i);
      aURIs[i] = aScanner.getNamespaceBindingURI (i);
    }
    return new StaxNamespaceContext (aPrefixes, aURIs);
  }

  /**
   * Resolves a prefix with the bindings of a scanner, with the same rules as this class.
   *
   * @param aScanner
   *        The scanner. May not be <code>null</code>.
   * @param sPrefix
   *        The prefix. May not be <code>null</code>.
   * @return The URI or <code>null</code> if the prefix is not bound
   */
  @Nullable
  static String getNamespaceURI (@NonNull final XmlScanner aScanner, @NonNull final String sPrefix)
  {
    if (XMLConstants.XML_NS_PREFIX.equals (sPrefix))
      return XMLConstants.XML_NS_URI;
    if (XMLConstants.XMLNS_ATTRIBUTE.equals (sPrefix))
      return XMLConstants.XMLNS_ATTRIBUTE_NS_URI;
    final String ret = aScanner.getNamespaceURI (sPrefix);
    // an undeclared default namespace (xmlns="") is the same as none
    return ret == null || ret.isEmpty () ? null : ret;
  }

  @Nullable
  public String getNamespaceURI (final String sPrefix)
  {
    if (sPrefix == null)
      throw new IllegalArgumentException ("The prefix must not be null");
    if (XMLConstants.XML_NS_PREFIX.equals (sPrefix))
      return XMLConstants.XML_NS_URI;
    if (XMLConstants.XMLNS_ATTRIBUTE.equals (sPrefix))
      return XMLConstants.XMLNS_ATTRIBUTE_NS_URI;
    for (int i = m_aPrefixes.length - 1; i >= 0; i--)
      if (m_aPrefixes[i].equals (sPrefix))
        return m_aURIs[i].isEmpty () ? null : m_aURIs[i];
    return null;
  }

  @NonNull
  private List <String> _getPrefixes (@NonNull final String sURI)
  {
    final List <String> ret = new ArrayList <> ();
    if (XMLConstants.XML_NS_URI.equals (sURI))
      ret.add (XMLConstants.XML_NS_PREFIX);
    else
      if (XMLConstants.XMLNS_ATTRIBUTE_NS_URI.equals (sURI))
        ret.add (XMLConstants.XMLNS_ATTRIBUTE);
      else
        if (!sURI.isEmpty ())
        {
          // from the innermost binding: a prefix counts only if no later binding hides it
          for (int i = m_aPrefixes.length - 1; i >= 0; i--)
          {
            final String sPrefix = m_aPrefixes[i];
            if (m_aURIs[i].equals (sURI) && !ret.contains (sPrefix) && sURI.equals (getNamespaceURI (sPrefix)))
              ret.add (sPrefix);
          }
        }
    return ret;
  }

  @Nullable
  public String getPrefix (final String sURI)
  {
    if (sURI == null)
      throw new IllegalArgumentException ("The namespace URI must not be null");
    final List <String> aPrefixes = _getPrefixes (sURI);
    return aPrefixes.isEmpty () ? null : aPrefixes.get (0);
  }

  @NonNull
  public Iterator <String> getPrefixes (final String sURI)
  {
    if (sURI == null)
      throw new IllegalArgumentException ("The namespace URI must not be null");
    return _getPrefixes (sURI).iterator ();
  }
}
