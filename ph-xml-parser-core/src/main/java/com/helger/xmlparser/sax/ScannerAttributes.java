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
package com.helger.xmlparser.sax;

import org.jspecify.annotations.NonNull;
import org.xml.sax.ext.Attributes2;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.parser.XmlName;
import com.helger.xmlparser.parser.XmlScanner;

/**
 * The SAX view of the attributes of the current start tag of the scanner. No copies are made:
 * values are turned into strings only when asked for. Valid only during the startElement call.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class ScannerAttributes implements Attributes2
{
  private final XmlScanner m_aScanner;
  private final boolean m_bNamespaces;

  ScannerAttributes (@NonNull final XmlScanner aScanner, final boolean bNamespaces)
  {
    m_aScanner = aScanner;
    m_bNamespaces = bNamespaces;
  }

  private boolean _isValid (final int nIndex)
  {
    return nIndex >= 0 && nIndex < m_aScanner.getAttributeCount ();
  }

  public int getLength ()
  {
    return m_aScanner.getAttributeCount ();
  }

  public String getURI (final int nIndex)
  {
    if (!_isValid (nIndex))
      return null;
    return m_aScanner.getAttributeURI (nIndex);
  }

  public String getLocalName (final int nIndex)
  {
    if (!_isValid (nIndex))
      return null;
    // Like the JDK parser: the qualified name when namespace processing is off
    return m_bNamespaces ? m_aScanner.getAttributeName (nIndex).getLocalName () : m_aScanner.getAttributeName (nIndex)
                                                                                           .getQName ();
  }

  public String getQName (final int nIndex)
  {
    if (!_isValid (nIndex))
      return null;
    return m_aScanner.getAttributeName (nIndex).getQName ();
  }

  public String getType (final int nIndex)
  {
    if (!_isValid (nIndex))
      return null;
    return m_aScanner.getAttributeType (nIndex);
  }

  public String getValue (final int nIndex)
  {
    if (!_isValid (nIndex))
      return null;
    return m_aScanner.getAttributeValue (nIndex);
  }

  public int getIndex (final String sURI, final String sLocalName)
  {
    if (sURI == null || sLocalName == null)
      return -1;
    final int n = m_aScanner.getAttributeCount ();
    for (int i = 0; i < n; i++)
    {
      // the same local name as getLocalName (int): the qualified name when namespace processing is off
      final XmlName aName = m_aScanner.getAttributeName (i);
      if ((m_bNamespaces ? aName.getLocalName () : aName.getQName ()).equals (sLocalName) &&
          m_aScanner.getAttributeURI (i).equals (sURI))
        return i;
    }
    return -1;
  }

  public int getIndex (final String sQName)
  {
    if (sQName == null)
      return -1;
    final int n = m_aScanner.getAttributeCount ();
    for (int i = 0; i < n; i++)
      if (m_aScanner.getAttributeName (i).getQName ().equals (sQName))
        return i;
    return -1;
  }

  public String getType (final String sURI, final String sLocalName)
  {
    return getType (getIndex (sURI, sLocalName));
  }

  public String getType (final String sQName)
  {
    return getType (getIndex (sQName));
  }

  public String getValue (final String sURI, final String sLocalName)
  {
    return getValue (getIndex (sURI, sLocalName));
  }

  public String getValue (final String sQName)
  {
    return getValue (getIndex (sQName));
  }

  // Attributes2 requires ArrayIndexOutOfBoundsException for a bad index, while the Attributes
  // getters return null
  private int _checkIndex (final int nIndex)
  {
    if (!_isValid (nIndex))
      throw new ArrayIndexOutOfBoundsException ("Invalid attribute index " + nIndex);
    return nIndex;
  }

  // Attributes2 requires IllegalArgumentException for an unknown name
  private int _checkName (final int nIndex)
  {
    if (nIndex < 0)
      throw new IllegalArgumentException ("No such attribute");
    return nIndex;
  }

  public boolean isDeclared (final int nIndex)
  {
    return m_aScanner.getAttributeDecl (_checkIndex (nIndex)) != null;
  }

  public boolean isDeclared (final String sQName)
  {
    return isDeclared (_checkName (getIndex (sQName)));
  }

  public boolean isDeclared (final String sURI, final String sLocalName)
  {
    return isDeclared (_checkName (getIndex (sURI, sLocalName)));
  }

  public boolean isSpecified (final int nIndex)
  {
    return m_aScanner.isAttributeSpecified (_checkIndex (nIndex));
  }

  public boolean isSpecified (final String sURI, final String sLocalName)
  {
    return isSpecified (_checkName (getIndex (sURI, sLocalName)));
  }

  public boolean isSpecified (final String sQName)
  {
    return isSpecified (_checkName (getIndex (sQName)));
  }
}
