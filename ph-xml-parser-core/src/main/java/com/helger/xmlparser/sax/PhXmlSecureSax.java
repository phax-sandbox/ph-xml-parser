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

import javax.xml.XMLConstants;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;

import org.jspecify.annotations.NonNull;
import org.xml.sax.SAXException;
import org.xml.sax.XMLReader;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Preconfigured SAX parsers for untrusted documents, following the OWASP "XML External Entity
 * Prevention Cheat Sheet":
 * <ul>
 * <li>no DOCTYPE at all (the Apache feature <code>disallow-doctype-decl</code>): a document with a
 * document type declaration is a fatal error. The variants with <code>bAllowDoctype</code> accept
 * one and process the internal subset, but never read anything external;</li>
 * <li>no external general or parameter entities and no external DTD subset, and no access to
 * external DTDs or schemas ({@link XMLConstants#ACCESS_EXTERNAL_DTD} and
 * {@link XMLConstants#ACCESS_EXTERNAL_SCHEMA} empty, on the parsers and readers);</li>
 * <li>secure processing on, with the limits on entity expansions (billion laughs), entity sizes,
 * attributes, element depth and name length;</li>
 * <li>no XInclude, namespace processing on, not validating.</li>
 * </ul>
 * Switching on validation reads the external DTD subset and external entities whatever the
 * features say (as with the JDK); the access properties of the parsers and readers still refuse
 * them.
 *
 * @author Philip Helger
 * @since 0.9.1
 */
@Immutable
public final class PhXmlSecureSax
{
  private PhXmlSecureSax ()
  {}

  /**
   * @return A new namespace aware SAX parser factory of the fast flavour that rejects any DOCTYPE
   *         and reads nothing external. Never <code>null</code>.
   */
  @NonNull
  public static SAXParserFactory newSAXParserFactory ()
  {
    return newSAXParserFactory (EParserFlavour.FAST, false);
  }

  /**
   * @param eFlavour
   *        The parser flavour. May not be <code>null</code>.
   * @param bAllowDoctype
   *        <code>true</code> to accept a document type declaration (its internal subset is
   *        processed, nothing external is read), <code>false</code> to reject it
   * @return A new namespace aware SAX parser factory that reads nothing external. The access
   *         properties can only be set on the parsers it creates: use
   *         {@link #newSAXParser(EParserFlavour, boolean)} where a caller could switch on
   *         validation. Never <code>null</code>.
   */
  @NonNull
  public static SAXParserFactory newSAXParserFactory (@NonNull final EParserFlavour eFlavour, final boolean bAllowDoctype)
  {
    final PhXmlSAXParserFactory ret = new PhXmlSAXParserFactory (eFlavour);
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
    catch (final ParserConfigurationException | SAXException ex)
    {
      // all of them are supported
      throw new IllegalStateException ("Failed to configure the SAX parser factory", ex);
    }
    return ret;
  }

  /**
   * @return A new namespace aware SAX parser of the fast flavour that rejects any DOCTYPE and
   *         reads nothing external. Never <code>null</code>.
   */
  @NonNull
  public static SAXParser newSAXParser ()
  {
    return newSAXParser (EParserFlavour.FAST, false);
  }

  /**
   * @param eFlavour
   *        The parser flavour. May not be <code>null</code>.
   * @param bAllowDoctype
   *        <code>true</code> to accept a document type declaration (its internal subset is
   *        processed, nothing external is read), <code>false</code> to reject it
   * @return A new namespace aware SAX parser that reads nothing external. Never
   *         <code>null</code>.
   */
  @NonNull
  public static SAXParser newSAXParser (@NonNull final EParserFlavour eFlavour, final boolean bAllowDoctype)
  {
    try
    {
      final SAXParser ret = newSAXParserFactory (eFlavour, bAllowDoctype).newSAXParser ();
      ret.setProperty (XMLConstants.ACCESS_EXTERNAL_DTD, "");
      ret.setProperty (XMLConstants.ACCESS_EXTERNAL_SCHEMA, "");
      return ret;
    }
    catch (final ParserConfigurationException | SAXException ex)
    {
      // all of them are supported
      throw new IllegalStateException ("Failed to create the SAX parser", ex);
    }
  }

  /**
   * @return A new namespace aware SAX reader of the fast flavour that rejects any DOCTYPE and reads
   *         nothing external. Never <code>null</code>.
   */
  @NonNull
  public static XMLReader newXMLReader ()
  {
    return newXMLReader (EParserFlavour.FAST, false);
  }

  /**
   * @param eFlavour
   *        The parser flavour. May not be <code>null</code>.
   * @param bAllowDoctype
   *        <code>true</code> to accept a document type declaration (its internal subset is
   *        processed, nothing external is read), <code>false</code> to reject it
   * @return A new namespace aware SAX reader that reads nothing external. Never <code>null</code>.
   */
  @NonNull
  public static XMLReader newXMLReader (@NonNull final EParserFlavour eFlavour, final boolean bAllowDoctype)
  {
    try
    {
      return newSAXParser (eFlavour, bAllowDoctype).getXMLReader ();
    }
    catch (final SAXException ex)
    {
      // cannot happen with ph-xml-parser
      throw new IllegalStateException ("Failed to create the SAX reader", ex);
    }
  }
}
