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
import java.util.List;

import javax.xml.namespace.QName;
import javax.xml.stream.Location;
import javax.xml.stream.XMLEventFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import javax.xml.stream.events.EntityDeclaration;
import javax.xml.stream.events.NotationDeclaration;
import javax.xml.stream.events.XMLEvent;
import javax.xml.stream.util.XMLEventAllocator;
import javax.xml.stream.util.XMLEventConsumer;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;

import com.helger.annotation.concurrent.NotThreadSafe;

/**
 * The default {@link XMLEventAllocator} of ph-xml-parser: creates the event for the current state
 * of any {@link XMLStreamReader}. End elements, comments, processing instructions, entity
 * references and the end of the document come from the JDK's {@link XMLEventFactory}; all other
 * events are own classes: start document, start element, attributes (with their DTD type and
 * whether specified), namespaces and character data (written as XML by
 * {@link javax.xml.stream.events.XMLEvent#writeAsEncodedUnicode}, which the JDK's do not), the DTD
 * (with its entity and notation declarations) and entity declarations.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class PhXmlXMLEventAllocator implements XMLEventAllocator
{
  // not thread-safe either: its location is set before each event
  private final XMLEventFactory m_aFactory = XMLEventFactory.newDefaultFactory ();

  @NonNull
  public XMLEventAllocator newInstance ()
  {
    return new PhXmlXMLEventAllocator ();
  }

  @NonNull
  private static Location _snapshot (@NonNull final XMLStreamReader aReader)
  {
    final Location aLoc = aReader.getLocation ();
    if (aLoc instanceof StaxLocation || aLoc == null)
      return aLoc == null ? StaxLocation.UNKNOWN : aLoc;

    // another reader's location may be a live view
    return new StaxLocation (aLoc.getLineNumber (), aLoc.getColumnNumber (), aLoc.getPublicId (), aLoc.getSystemId ());
  }

  @NonNull
  private static String _nonNull (@Nullable final String s)
  {
    return s == null ? "" : s;
  }

  @NonNull
  private static List <StaxNamespace> _getNamespaces (@NonNull final XMLStreamReader aReader,
                                                      @NonNull final Location aLocation)
  {
    final int nCount = aReader.getNamespaceCount ();
    final List <StaxNamespace> ret = new ArrayList <> (nCount);
    for (int i = 0; i < nCount; i++)
    {
      // null for an undeclaration of the default namespace (xmlns=""), as with the JDK
      final String sURI = aReader.getNamespaceURI (i);
      ret.add (new StaxNamespace (_nonNull (aReader.getNamespacePrefix (i)), sURI, aLocation));
    }
    return ret;
  }

  @Nullable
  @SuppressWarnings ("unchecked")
  private static List <EntityDeclaration> _getEntities (@NonNull final XMLStreamReader aReader)
  {
    final Object aValue = aReader.getProperty (PhXmlXMLStreamReader.PROPERTY_ENTITIES);
    return aValue instanceof List <?> ? (List <EntityDeclaration>) aValue : null;
  }

  @Nullable
  @SuppressWarnings ("unchecked")
  private static List <NotationDeclaration> _getNotations (@NonNull final XMLStreamReader aReader)
  {
    final Object aValue = aReader.getProperty (PhXmlXMLStreamReader.PROPERTY_NOTATIONS);
    if (aValue instanceof final List <?> aList && !aList.isEmpty ())
      return (List <NotationDeclaration>) aList;

    // as with the JDK's DTD event: null if there is none
    return null;
  }

  @NonNull
  private static EntityDeclaration _getEntityDeclaration (@NonNull final XMLStreamReader aReader,
                                                          @NonNull final String sName)
  {
    final List <EntityDeclaration> aEntities = _getEntities (aReader);
    if (aEntities != null)
      for (final EntityDeclaration aDecl : aEntities)
        if (aDecl.getName ().equals (sName))
          return aDecl;

    // an undeclared or skipped entity: what the reader knows about it
    return new StaxEntityDeclaration (sName, aReader.getText (), null, null, null, null);
  }

  @NonNull
  public XMLEvent allocate (final XMLStreamReader aReader) throws XMLStreamException
  {
    final Location aLocation = _snapshot (aReader);
    m_aFactory.setLocation (aLocation);
    final int nEventType = aReader.getEventType ();
    switch (nEventType)
    {
      case XMLStreamConstants.START_DOCUMENT:
        return new StaxStartDocument (aLocation.getSystemId (),
                                      aReader.getCharacterEncodingScheme (),
                                      aReader.getVersion (),
                                      aReader.isStandalone (),
                                      aReader.standaloneSet (),
                                      aLocation);
      case XMLStreamConstants.START_ELEMENT:
      {
        final int nCount = aReader.getAttributeCount ();
        final List <StaxAttribute> aAttrs = new ArrayList <> (nCount);
        for (int i = 0; i < nCount; i++)
        {
          final QName aName = aReader.getAttributeName (i);
          aAttrs.add (new StaxAttribute (aName,
                                         aReader.getAttributeValue (i),
                                         aReader.getAttributeType (i),
                                         aReader.isAttributeSpecified (i),
                                         aLocation));
        }
        return new StaxStartElement (new QName (_nonNull (aReader.getNamespaceURI ()),
                                                aReader.getLocalName (),
                                                _nonNull (aReader.getPrefix ())),
                                     aAttrs,
                                     _getNamespaces (aReader, aLocation),
                                     aReader.getNamespaceContext (),
                                     aLocation);
      }
      case XMLStreamConstants.END_ELEMENT:
        return m_aFactory.createEndElement (_nonNull (aReader.getPrefix ()),
                                            _nonNull (aReader.getNamespaceURI ()),
                                            aReader.getLocalName (),
                                            _getNamespaces (aReader, aLocation).iterator ());
      case XMLStreamConstants.CHARACTERS:
        return new StaxCharacters (aReader.getText (), false, false, aLocation);
      case XMLStreamConstants.SPACE:
        return new StaxCharacters (aReader.getText (), false, true, aLocation);
      case XMLStreamConstants.CDATA:
        return new StaxCharacters (aReader.getText (), true, false, aLocation);
      case XMLStreamConstants.COMMENT:
        return m_aFactory.createComment (aReader.getText ());
      case XMLStreamConstants.PROCESSING_INSTRUCTION:
        return m_aFactory.createProcessingInstruction (aReader.getPITarget (), aReader.getPIData ());
      case XMLStreamConstants.ENTITY_REFERENCE:
      {
        final String sName = aReader.getLocalName ();
        return m_aFactory.createEntityReference (sName, _getEntityDeclaration (aReader, sName));
      }
      case XMLStreamConstants.DTD:
        return new StaxDtd (aReader.getText (), _getEntities (aReader), _getNotations (aReader), aLocation);
      case XMLStreamConstants.END_DOCUMENT:
        return m_aFactory.createEndDocument ();
      default:
        throw new XMLStreamException ("Unsupported event type " + PhXmlXMLStreamReader.getEventTypeName (nEventType),
                                      aLocation);
    }
  }

  public void allocate (final XMLStreamReader aReader, final XMLEventConsumer aConsumer) throws XMLStreamException
  {
    aConsumer.add (allocate (aReader));
  }
}
