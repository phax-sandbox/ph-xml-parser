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

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import java.util.List;

import javax.xml.XMLConstants;
import javax.xml.parsers.SAXParser;
import javax.xml.parsers.SAXParserFactory;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;
import org.xml.sax.XMLReader;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Property test: after any sequence of setters, the getters of {@link PhXmlSAXParserFactory}, of
 * the {@link SAXParser} it creates and of its {@link XMLReader} answer as those of the JDK (JAXP
 * and SAX 2 specify them).
 *
 * @author Philip Helger
 */
public final class SAXParserFactoryGettersPropertyTest
{
  private static final Schema SCHEMA;
  static
  {
    try
    {
      SCHEMA = SchemaFactory.newDefaultInstance ()
                            .newSchema (new StreamSource (new NonBlockingStringReader ("<xs:schema xmlns:xs='http://www.w3.org/2001/XMLSchema'>" +
                                                                                       "<xs:element name='a'/></xs:schema>")));
    }
    catch (final Exception ex)
    {
      throw new IllegalStateException (ex);
    }
  }
  private static final List <String> FEATURES = List.of ("http://xml.org/sax/features/namespaces",
                                                         "http://xml.org/sax/features/namespace-prefixes",
                                                         "http://xml.org/sax/features/validation",
                                                         "http://xml.org/sax/features/external-general-entities",
                                                         "http://xml.org/sax/features/external-parameter-entities",
                                                         XMLConstants.FEATURE_SECURE_PROCESSING);

  private static void _apply (@NonNull final SAXParserFactory aFactory, final int nOp) throws Exception
  {
    final boolean bValue = (nOp & 1) != 0;
    switch ((nOp >> 1) % 5)
    {
      case 0 -> aFactory.setNamespaceAware (bValue);
      case 1 -> aFactory.setValidating (bValue);
      case 2 -> aFactory.setXIncludeAware (bValue);
      case 3 -> aFactory.setSchema (bValue ? SCHEMA : null);
      default -> aFactory.setFeature (FEATURES.get ((nOp >> 4) % FEATURES.size ()), bValue);
    }
  }

  @NonNull
  private static String _describe (@NonNull final SAXParserFactory aFactory) throws Exception
  {
    final StringBuilder aSB = new StringBuilder ();
    aSB.append ("factory ns=")
       .append (aFactory.isNamespaceAware ())
       .append (" validating=")
       .append (aFactory.isValidating ())
       .append (" xinclude=")
       .append (aFactory.isXIncludeAware ())
       .append (" schema=")
       .append (aFactory.getSchema () != null);
    for (final String sFeature : FEATURES)
      aSB.append ('\n').append (sFeature).append ('=').append (aFactory.getFeature (sFeature));
    final SAXParser aParser = aFactory.newSAXParser ();
    aSB.append ("\nparser ns=")
       .append (aParser.isNamespaceAware ())
       .append (" validating=")
       .append (aParser.isValidating ())
       .append (" xinclude=")
       .append (aParser.isXIncludeAware ())
       .append (" schema=")
       .append (aParser.getSchema () != null);
    final XMLReader aReader = aParser.getXMLReader ();
    for (final String sFeature : FEATURES)
      aSB.append ("\nreader ").append (sFeature).append ('=').append (_getFeature (aReader, sFeature));
    return aSB.toString ();
  }

  @Nullable
  private static Object _getFeature (@NonNull final XMLReader aReader, @NonNull final String sFeature)
  {
    try
    {
      return Boolean.valueOf (aReader.getFeature (sFeature));
    }
    catch (final Exception ex)
    {
      return ex.getClass ().getSimpleName ();
    }
  }

  @Test
  public void testGettersLikeJdk ()
  {
    new PropertyChecker ().forAll (Generators.of (EParserFlavour.values ()),
                                   Generators.lists (Generators.ints (0, 1000), 0, 12),
                                   (eFlavour, aOps) -> {
                                     final SAXParserFactory aJdk = SAXParserFactory.newDefaultInstance ();
                                     final SAXParserFactory aOwn = new PhXmlSAXParserFactory (eFlavour);
                                     final StringBuilder aLog = new StringBuilder (eFlavour.toString ());
                                     for (final Integer aOp : aOps)
                                     {
                                       aLog.append (' ').append (aOp);
                                       _apply (aJdk, aOp.intValue ());
                                       _apply (aOwn, aOp.intValue ());
                                     }
                                     assertEquals (aLog.toString (), _describe (aJdk), _describe (aOwn));
                                     if (aOwn.getSchema () != null)
                                       assertSame (SCHEMA, aOwn.newSAXParser ().getSchema ());
                                   });
  }
}
