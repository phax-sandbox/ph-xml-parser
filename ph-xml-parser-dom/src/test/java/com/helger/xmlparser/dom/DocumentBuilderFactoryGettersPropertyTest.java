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

import static org.junit.Assert.assertEquals;

import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.Schema;
import javax.xml.validation.SchemaFactory;

import org.jspecify.annotations.NonNull;
import org.junit.Test;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.unittest.property.Generators;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Property test: after any sequence of setters, the getters of {@link PhXmlDocumentBuilderFactory}
 * and of the {@link DocumentBuilder} it creates answer as those of the JDK (JAXP specifies them).
 *
 * @author Philip Helger
 */
public final class DocumentBuilderFactoryGettersPropertyTest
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

  private static void _apply (@NonNull final DocumentBuilderFactory aFactory, final int nOp) throws Exception
  {
    final boolean bValue = (nOp & 1) != 0;
    switch ((nOp >> 1) % 9)
    {
      case 0 -> aFactory.setNamespaceAware (bValue);
      case 1 -> aFactory.setValidating (bValue);
      case 2 -> aFactory.setXIncludeAware (bValue);
      case 3 -> aFactory.setSchema (bValue ? SCHEMA : null);
      case 4 -> aFactory.setIgnoringComments (bValue);
      case 5 -> aFactory.setCoalescing (bValue);
      case 6 -> aFactory.setExpandEntityReferences (bValue);
      case 7 -> aFactory.setIgnoringElementContentWhitespace (bValue);
      default -> aFactory.setFeature (XMLConstants.FEATURE_SECURE_PROCESSING, bValue);
    }
  }

  @NonNull
  private static String _describe (@NonNull final DocumentBuilderFactory aFactory) throws Exception
  {
    final DocumentBuilder aBuilder = aFactory.newDocumentBuilder ();
    return "factory ns=" +
           aFactory.isNamespaceAware () +
           " validating=" +
           aFactory.isValidating () +
           " xinclude=" +
           aFactory.isXIncludeAware () +
           " schema=" +
           (aFactory.getSchema () != null) +
           " comments=" +
           aFactory.isIgnoringComments () +
           " coalescing=" +
           aFactory.isCoalescing () +
           " expand=" +
           aFactory.isExpandEntityReferences () +
           " ecw=" +
           aFactory.isIgnoringElementContentWhitespace () +
           " secure=" +
           aFactory.getFeature (XMLConstants.FEATURE_SECURE_PROCESSING) +
           "\nbuilder ns=" +
           aBuilder.isNamespaceAware () +
           " validating=" +
           aBuilder.isValidating () +
           " xinclude=" +
           aBuilder.isXIncludeAware () +
           " schema=" +
           (aBuilder.getSchema () != null);
  }

  @Test
  public void testGettersLikeJdk ()
  {
    new PropertyChecker ().forAll (Generators.of (EParserFlavour.values ()),
                                   Generators.lists (Generators.ints (0, 1000), 0, 12),
                                   (eFlavour, aOps) -> {
                                     final DocumentBuilderFactory aJdk = DocumentBuilderFactory.newDefaultInstance ();
                                     final DocumentBuilderFactory aOwn = new PhXmlDocumentBuilderFactory (eFlavour);
                                     final StringBuilder aLog = new StringBuilder (eFlavour.toString ());
                                     for (final Integer aOp : aOps)
                                     {
                                       aLog.append (' ').append (aOp);
                                       _apply (aJdk, aOp.intValue ());
                                       _apply (aOwn, aOp.intValue ());
                                     }
                                     assertEquals (aLog.toString (), _describe (aJdk), _describe (aOwn));
                                   });
  }
}
