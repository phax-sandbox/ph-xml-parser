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

import java.io.IOException;

import javax.xml.parsers.DocumentBuilder;
import javax.xml.transform.dom.DOMSource;
import javax.xml.validation.Schema;
import javax.xml.validation.Validator;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.compact.CompactDomBuilder;
import com.helger.xmlparser.dom.fast.FastDOMImplementation;
import com.helger.xmlparser.dom.fast.FastDomBuilder;
import com.helger.xmlparser.parser.EParserFlavour;
import com.helger.xmlparser.parser.SymbolTable;
import com.helger.xmlparser.parser.XmlParserSettings;
import com.helger.xmlparser.parser.XmlScanner;
import com.helger.xmlparser.xinclude.XIncludeScanner;

/**
 * The JAXP {@link DocumentBuilder} of ph-xml-parser. The fast flavour builds a mutable
 * {@link com.helger.xmlparser.dom.fast.FastDocument}, the compact flavour a read-only
 * {@link com.helger.xmlparser.dom.compact.CompactDocument}. {@link #newDocument()} always creates a
 * mutable document.
 * <p>
 * With a {@link Schema}, the document is validated after it is built (errors go to the error
 * handler); the tree is not augmented with schema default values.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class PhXmlDocumentBuilder extends DocumentBuilder
{
  private final EParserFlavour m_eFlavour;
  private final XmlParserSettings m_aSettings;
  private final DomBuildOptions m_aOptions;
  private final Schema m_aSchema;
  private final boolean m_bXIncludeAware;
  // The validating flag of the factory: with an XSD schema language DTD validation is off in the
  // settings, but the builder still validates
  private final boolean m_bValidating;
  private final SymbolTable m_aSymbols;
  private EntityResolver m_aEntityResolver;
  private ErrorHandler m_aErrorHandler;
  private XmlScanner m_aScanner;
  // Reused for all parses of the fast flavour: keeps its white space string cache between documents
  private FastDomBuilder m_aFastBuilder;

  PhXmlDocumentBuilder (@NonNull final EParserFlavour eFlavour,
                        @NonNull final XmlParserSettings aSettings,
                        @NonNull final DomBuildOptions aOptions,
                        @Nullable final Schema aSchema,
                        final boolean bXIncludeAware,
                        final boolean bValidating)
  {
    m_eFlavour = eFlavour;
    m_aSettings = aSettings;
    m_aOptions = aOptions;
    m_aSchema = aSchema;
    m_bXIncludeAware = bXIncludeAware;
    m_bValidating = bValidating;
    m_aSymbols = new SymbolTable (eFlavour.getSymbolTableCapacity (), eFlavour.getSymbolTableRetained ());
  }

  @NonNull
  private XmlScanner _getScanner ()
  {
    // Created once and reused for all parses (buffers, symbol table); the entity resolver is part of
    // the scanner's settings, so setEntityResolver drops the scanner
    if (m_aScanner == null)
    {
      final XmlParserSettings aSettings = m_aSettings.clone ();
      aSettings.setEntityResolver (m_aEntityResolver);
      // the XInclude scanner only when asked for: as long as its class is not loaded, the accessors of
      // XmlScanner stay monomorphic. Without namespaces nothing is included, as in the JDK
      m_aScanner = aSettings.isXIncludeAware () && aSettings.isNamespaceAware () ? XIncludeScanner.create (aSettings,
                                                                                                          m_aSymbols)
                                                                                  : new XmlScanner (aSettings, m_aSymbols);
    }
    return m_aScanner;
  }

  @Override
  public Document parse (final InputSource aIS) throws SAXException, IOException
  {
    if (aIS == null)
      throw new IllegalArgumentException ("InputSource cannot be null");
    final XmlScanner aScanner = _getScanner ();
    aScanner.setErrorHandler (m_aErrorHandler);
    try
    {
      aScanner.setInput (aIS);
      final Document ret;
      if (m_eFlavour == EParserFlavour.COMPACT)
        ret = new CompactDomBuilder (m_aOptions).build (aScanner, aScanner.getSystemId ());
      else
      {
        if (m_aFastBuilder == null)
          m_aFastBuilder = new FastDomBuilder (m_aOptions);
        ret = m_aFastBuilder.build (aScanner, aScanner.getSystemId ());
      }
      if (m_aSchema != null)
      {
        final Validator aValidator = m_aSchema.newValidator ();
        aValidator.setErrorHandler (m_aErrorHandler);
        aValidator.validate (new DOMSource (ret, aIS.getSystemId ()));
      }
      return ret;
    }
    finally
    {
      // Releases the input but keeps the buffers for the next parse
      aScanner.reset ();
    }
  }

  @Override
  public boolean isNamespaceAware ()
  {
    return m_aOptions.isNamespaceAware ();
  }

  @Override
  public boolean isValidating ()
  {
    return m_bValidating;
  }

  @Override
  public void setEntityResolver (final EntityResolver aER)
  {
    m_aEntityResolver = aER;
    m_aScanner = null;
  }

  @Override
  public void setErrorHandler (final ErrorHandler aEH)
  {
    m_aErrorHandler = aEH;
  }

  @Override
  public Document newDocument ()
  {
    return FastDOMImplementation.getInstance ().createDocument (null, null, null);
  }

  @Override
  public DOMImplementation getDOMImplementation ()
  {
    return FastDOMImplementation.getInstance ();
  }

  @Override
  public Schema getSchema ()
  {
    return m_aSchema;
  }

  @Override
  public boolean isXIncludeAware ()
  {
    return m_bXIncludeAware;
  }

  @Override
  public void reset ()
  {
    m_aEntityResolver = null;
    m_aErrorHandler = null;
    m_aScanner = null;
  }
}
