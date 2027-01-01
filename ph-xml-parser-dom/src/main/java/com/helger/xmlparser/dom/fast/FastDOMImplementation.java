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
package com.helger.xmlparser.dom.fast;

import org.jspecify.annotations.NonNull;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.parser.EXmlNameRules;
import com.helger.xmlparser.parser.XmlChars;

/**
 * The DOM implementation of the fast DOM (DOM Level 3 Core and XML).
 *
 * @author Philip Helger
 */
@Immutable
public final class FastDOMImplementation implements DOMImplementation
{
  private static final FastDOMImplementation INSTANCE = new FastDOMImplementation ();

  private FastDOMImplementation ()
  {}

  /**
   * @return The singleton instance. Never <code>null</code>.
   */
  @NonNull
  public static FastDOMImplementation getInstance ()
  {
    return INSTANCE;
  }

  public boolean hasFeature (final String sFeature, final String sVersion)
  {
    if (sFeature == null)
      return false;
    final String sRealFeature = sFeature.startsWith ("+") ? sFeature.substring (1) : sFeature;
    if (!sRealFeature.equalsIgnoreCase ("Core") && !sRealFeature.equalsIgnoreCase ("XML"))
      return false;
    return sVersion == null ||
           sVersion.isEmpty () ||
           sVersion.equals ("1.0") ||
           sVersion.equals ("2.0") ||
           sVersion.equals ("3.0");
  }

  public DocumentType createDocumentType (final String sQualifiedName, final String sPublicId, final String sSystemId)
  {
    if (!XmlChars.isName (sQualifiedName, EXmlNameRules.FIFTH_EDITION))
      throw FastDomHelper.invalidCharacter (sQualifiedName);
    if (!XmlChars.isQName (sQualifiedName, EXmlNameRules.FIFTH_EDITION))
      throw FastDomHelper.namespace ("The qualified name '" + sQualifiedName + "' is malformed");
    return new FastDocumentType (null, sQualifiedName, sPublicId, sSystemId, null);
  }

  public Document createDocument (final String sNamespaceURI, final String sQualifiedName, final DocumentType aDoctype)
  {
    // A document type from another implementation, or one already used with a document, cannot be
    // used for a new document
    if (aDoctype != null &&
        (!(aDoctype instanceof final FastDocumentType aFastDT) || aFastDT.getOwnerFastDocument () != null))
      throw FastDomHelper.wrongDocument ();
    final FastDocument ret = new FastDocument ();
    Element aElement = null;
    if (sQualifiedName != null)
      aElement = ret.createElementNS (sNamespaceURI, sQualifiedName);
    else
      if (sNamespaceURI != null)
        throw FastDomHelper.namespace ("A namespace URI requires a qualified name");
    if (aDoctype != null)
      ret.appendChild (aDoctype);
    if (aElement != null)
      ret.appendChild (aElement);
    return ret;
  }

  public Object getFeature (final String sFeature, final String sVersion)
  {
    return hasFeature (sFeature, sVersion) ? this : null;
  }
}
