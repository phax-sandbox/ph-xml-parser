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

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.sax.PhXmlXMLReader;

/**
 * Preconfigured DOM document builders for untrusted documents, following the OWASP "XML External
 * Entity Prevention Cheat Sheet":
 * <ul>
 * <li>no DOCTYPE at all (the Apache feature <code>disallow-doctype-decl</code>): a document with a
 * document type declaration is a fatal error. The variants with <code>bAllowDoctype</code> accept
 * one and process the internal subset, but never read anything external;</li>
 * <li>no external general or parameter entities and no external DTD subset, and no access to
 * external DTDs or schemas ({@link XMLConstants#ACCESS_EXTERNAL_DTD} and
 * {@link XMLConstants#ACCESS_EXTERNAL_SCHEMA} empty);</li>
 * <li>secure processing on, with the limits on entity expansions (billion laughs), entity sizes,
 * attributes, element depth and name length;</li>
 * <li>no XInclude, namespace processing on, not validating.</li>
 * </ul>
 * Switching on validation reads the external DTD subset and external entities whatever the
 * features say (as with the JDK); the access attributes still refuse them.
 *
 * @author Philip Helger
 * @since 0.9.1
 */
@Immutable
public final class PhXmlSecureDom
{
  private PhXmlSecureDom ()
  {}

  /**
   * @return A new namespace aware document builder factory of the fast flavour that rejects any
   *         DOCTYPE and reads nothing external. Never <code>null</code>.
   */
  @NonNull
  public static DocumentBuilderFactory newDocumentBuilderFactory ()
  {
    return newDocumentBuilderFactory (EParserFlavour.FAST, false);
  }

  /**
   * @param eFlavour
   *        The parser flavour. May not be <code>null</code>.
   * @param bAllowDoctype
   *        <code>true</code> to accept a document type declaration (its internal subset is
   *        processed, nothing external is read), <code>false</code> to reject it
   * @return A new namespace aware document builder factory that reads nothing external. Never
   *         <code>null</code>.
   */
  @NonNull
  public static DocumentBuilderFactory newDocumentBuilderFactory (@NonNull final EParserFlavour eFlavour,
                                                                  final boolean bAllowDoctype)
  {
    final PhXmlDocumentBuilderFactory ret = new PhXmlDocumentBuilderFactory (eFlavour);
    ret.setNamespaceAware (true);
    ret.setValidating (false);
    ret.setXIncludeAware (false);
    try
    {
      ret.setFeature (XMLConstants.FEATURE_SECURE_PROCESSING, true);
      ret.setFeature (PhXmlXMLReader.FEATURE_DISALLOW_DOCTYPE, !bAllowDoctype);
      ret.setFeature ("http://xml.org/sax/features/external-general-entities", false);
      ret.setFeature ("http://xml.org/sax/features/external-parameter-entities", false);
      ret.setFeature (PhXmlXMLReader.FEATURE_LOAD_EXTERNAL_DTD, false);
    }
    catch (final ParserConfigurationException ex)
    {
      // all of them are supported
      throw new IllegalStateException ("Failed to configure the document builder factory", ex);
    }
    ret.setAttribute (XMLConstants.ACCESS_EXTERNAL_DTD, "");
    ret.setAttribute (XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
    return ret;
  }

  /**
   * @return A new namespace aware document builder of the fast flavour that rejects any DOCTYPE
   *         and reads nothing external. Never <code>null</code>.
   */
  @NonNull
  public static DocumentBuilder newDocumentBuilder ()
  {
    return newDocumentBuilder (EParserFlavour.FAST, false);
  }

  /**
   * @param eFlavour
   *        The parser flavour. May not be <code>null</code>.
   * @param bAllowDoctype
   *        <code>true</code> to accept a document type declaration (its internal subset is
   *        processed, nothing external is read), <code>false</code> to reject it
   * @return A new namespace aware document builder that reads nothing external. Never
   *         <code>null</code>.
   */
  @NonNull
  public static DocumentBuilder newDocumentBuilder (@NonNull final EParserFlavour eFlavour, final boolean bAllowDoctype)
  {
    try
    {
      return newDocumentBuilderFactory (eFlavour, bAllowDoctype).newDocumentBuilder ();
    }
    catch (final ParserConfigurationException ex)
    {
      // all settings are supported
      throw new IllegalStateException ("Failed to create the document builder", ex);
    }
  }
}
