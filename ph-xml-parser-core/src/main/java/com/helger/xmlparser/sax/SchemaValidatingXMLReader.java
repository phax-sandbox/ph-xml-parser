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

import java.io.IOException;

import javax.xml.validation.Schema;
import javax.xml.validation.ValidatorHandler;

import org.jspecify.annotations.NonNull;
import org.xml.sax.ContentHandler;
import org.xml.sax.DTDHandler;
import org.xml.sax.EntityResolver;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXNotRecognizedException;
import org.xml.sax.SAXNotSupportedException;
import org.xml.sax.XMLReader;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * An {@link XMLReader} that validates against a {@link Schema} while parsing: the events of the
 * ph-xml-parser reader go through the schema's {@link ValidatorHandler} (of the JAXP implementation that
 * created the schema) to the application's content handler. Used for
 * {@link javax.xml.parsers.SAXParserFactory#setSchema(Schema)}.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class SchemaValidatingXMLReader implements XMLReader
{
  private final PhXmlXMLReader m_aReader;
  private final Schema m_aSchema;
  private ContentHandler m_aContentHandler;
  private ErrorHandler m_aErrorHandler;

  SchemaValidatingXMLReader (@NonNull final PhXmlXMLReader aReader, @NonNull final Schema aSchema)
  {
    m_aReader = aReader;
    m_aSchema = aSchema;
  }

  public boolean getFeature (final String sName) throws SAXNotRecognizedException, SAXNotSupportedException
  {
    return m_aReader.getFeature (sName);
  }

  public void setFeature (final String sName, final boolean bValue) throws SAXNotRecognizedException,
                                                                    SAXNotSupportedException
  {
    m_aReader.setFeature (sName, bValue);
  }

  public Object getProperty (final String sName) throws SAXNotRecognizedException, SAXNotSupportedException
  {
    return m_aReader.getProperty (sName);
  }

  public void setProperty (final String sName, final Object aValue) throws SAXNotRecognizedException,
                                                                    SAXNotSupportedException
  {
    m_aReader.setProperty (sName, aValue);
  }

  public void setEntityResolver (final EntityResolver aResolver)
  {
    m_aReader.setEntityResolver (aResolver);
  }

  public EntityResolver getEntityResolver ()
  {
    return m_aReader.getEntityResolver ();
  }

  public void setDTDHandler (final DTDHandler aHandler)
  {
    m_aReader.setDTDHandler (aHandler);
  }

  public DTDHandler getDTDHandler ()
  {
    return m_aReader.getDTDHandler ();
  }

  public void setContentHandler (final ContentHandler aHandler)
  {
    // kept here: the reader's content handler is the ValidatorHandler during a parse
    m_aContentHandler = aHandler;
  }

  public ContentHandler getContentHandler ()
  {
    return m_aContentHandler;
  }

  public void setErrorHandler (final ErrorHandler aHandler)
  {
    m_aErrorHandler = aHandler;
  }

  public ErrorHandler getErrorHandler ()
  {
    return m_aErrorHandler;
  }

  public void parse (final InputSource aInput) throws IOException, SAXException
  {
    // a new ValidatorHandler per parse: it keeps the validation state of one document
    final ValidatorHandler aVH = m_aSchema.newValidatorHandler ();
    aVH.setContentHandler (m_aContentHandler);
    aVH.setErrorHandler (m_aErrorHandler);
    // the resources the validator loads itself (e.g. the documents of xsi:schemaLocation hints) are
    // resolved through the reader's entity resolver, as the JDK parser does
    final EntityResolver aResolver = m_aReader.getEntityResolver ();
    if (aResolver != null)
    {
      final boolean bUseResolver2 = m_aReader.getFeature ("http://xml.org/sax/features/use-entity-resolver2");
      aVH.setResourceResolver (new EntityResolverResourceResolver (aResolver, bUseResolver2));
    }
    m_aReader.setContentHandler (aVH);
    // validity errors of the schema and parse errors go to the same handler
    m_aReader.setErrorHandler (m_aErrorHandler);
    // XML Schema validation needs namespace URIs and local names, so the events must be namespace
    // aware; the previous value is restored afterwards
    final boolean bOldNamespaces = m_aReader.getFeature ("http://xml.org/sax/features/namespaces");
    if (!bOldNamespaces)
      m_aReader.setFeature ("http://xml.org/sax/features/namespaces", true);
    try
    {
      m_aReader.parse (aInput);
    }
    catch (final EntityResolverResourceResolver.ResolverFailureException ex)
    {
      // a checked exception of the entity resolver, wrapped to get through the validator
      if (ex.getCause () instanceof final IOException aIOEx)
        throw aIOEx;
      throw (SAXException) ex.getCause ();
    }
    finally
    {
      if (!bOldNamespaces)
        m_aReader.setFeature ("http://xml.org/sax/features/namespaces", false);
    }
  }

  public void parse (final String sSystemID) throws IOException, SAXException
  {
    parse (new InputSource (sSystemID));
  }
}
