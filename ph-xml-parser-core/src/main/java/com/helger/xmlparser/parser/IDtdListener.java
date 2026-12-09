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
package com.helger.xmlparser.parser;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.SAXException;

/**
 * Receives the events of the document type declaration while the scanner reads it. All methods
 * have empty defaults. The order is that of SAX: {@link #startDTD}, the declarations of the
 * internal subset, the external subset between {@link #startEntity} and {@link #endEntity} with the
 * name <code>[dtd]</code>, {@link #endDTD}.
 *
 * @author Philip Helger
 */
public interface IDtdListener
{
  /**
   * Start of the document type declaration, called before the internal subset is read.
   *
   * @param sName
   *        The name of the document element as declared
   * @param sPublicID
   *        The public ID of the external subset. May be <code>null</code>.
   * @param sSystemID
   *        The system ID of the external subset as declared (not resolved). May be <code>null</code>.
   * @throws SAXException
   *         from the handler
   */
  default void startDTD (@NonNull final String sName,
                         @Nullable final String sPublicID,
                         @Nullable final String sSystemID) throws SAXException
  {}

  /**
   * End of the document type declaration, called after the internal subset and the external subset
   * (if it is read).
   *
   * @throws SAXException
   *         from the handler
   */
  default void endDTD () throws SAXException
  {}

  /**
   * Start of a parameter entity or of the external subset (name <code>[dtd]</code>). Only called
   * if the entity boundaries are reported.
   *
   * @param sName
   *        The name, with a leading '%' for parameter entities
   * @throws SAXException
   *         from the handler
   */
  default void startEntity (@NonNull final String sName) throws SAXException
  {}

  /**
   * End of a parameter entity or of the external subset (name <code>[dtd]</code>). Only called if
   * the start was reported via {@link #startEntity(String)}.
   *
   * @param sName
   *        The name, with a leading '%' for parameter entities
   * @throws SAXException
   *         from the handler
   */
  default void endEntity (@NonNull final String sName) throws SAXException
  {}

  /**
   * A comment in the DTD.
   *
   * @param aBuf
   *        The buffer with the comment text. Only valid during the call.
   * @param nOfs
   *        The index of the first character in the buffer
   * @param nLen
   *        The number of characters
   * @throws SAXException
   *         from the handler
   */
  default void comment (final char @NonNull [] aBuf, final int nOfs, final int nLen) throws SAXException
  {}

  /**
   * A processing instruction in the DTD.
   *
   * @param sTarget
   *        The target of the processing instruction
   * @param sData
   *        The data of the processing instruction
   * @throws SAXException
   *         from the handler
   */
  default void processingInstruction (@NonNull final String sTarget, @NonNull final String sData) throws SAXException
  {}

  /**
   * An element type declaration. Not called for a duplicate declaration of the same element type.
   *
   * @param sName
   *        The name of the element type
   * @param sModel
   *        The content model in the form of SAX DeclHandler.elementDecl: <code>EMPTY</code>,
   *        <code>ANY</code> or a normalised model like <code>(#PCDATA|a)*</code>
   * @throws SAXException
   *         from the handler
   */
  default void elementDecl (@NonNull final String sName, @NonNull final String sModel) throws SAXException
  {}

  /**
   * An attribute declaration of an attribute-list declaration. Not called for an attribute that is
   * declared more than once for the same element type, nor when declarations are skipped.
   *
   * @param sElementName
   *        The name of the element type
   * @param sAttrName
   *        The name of the attribute
   * @param sType
   *        The type in the form of SAX DeclHandler.attributeDecl, e.g. <code>CDATA</code>,
   *        <code>NOTATION (a|b)</code> or <code>(x|y)</code>
   * @param sMode
   *        <code>#REQUIRED</code>, <code>#IMPLIED</code>, <code>#FIXED</code> or <code>null</code>
   * @param sValue
   *        The default value. May be <code>null</code>.
   * @throws SAXException
   *         from the handler
   */
  default void attributeDecl (@NonNull final String sElementName,
                              @NonNull final String sAttrName,
                              @NonNull final String sType,
                              @Nullable final String sMode,
                              @Nullable final String sValue) throws SAXException
  {}

  /**
   * The declaration of an internal (general or parameter) entity. Only the first declaration of an
   * entity is reported.
   *
   * @param sName
   *        The name of the entity, with a leading '%' for parameter entities
   * @param sValue
   *        The replacement text of the entity
   * @throws SAXException
   *         from the handler
   */
  default void internalEntityDecl (@NonNull final String sName, @NonNull final String sValue) throws SAXException
  {}

  /**
   * The declaration of an external parsed (general or parameter) entity. Only the first declaration
   * of an entity is reported.
   *
   * @param sName
   *        The name of the entity, with a leading '%' for parameter entities
   * @param sPublicID
   *        The public ID. May be <code>null</code>.
   * @param sSystemID
   *        The system ID, made absolute if {@link XmlParserSettings#isResolveDtdURIs()} is set
   * @throws SAXException
   *         from the handler
   */
  default void externalEntityDecl (@NonNull final String sName,
                                   @Nullable final String sPublicID,
                                   @NonNull final String sSystemID) throws SAXException
  {}

  /**
   * The declaration of an unparsed entity (with <code>NDATA</code>). Only the first declaration of
   * an entity is reported.
   *
   * @param sName
   *        The name of the entity
   * @param sPublicID
   *        The public ID. May be <code>null</code>.
   * @param sSystemID
   *        The system ID, made absolute if {@link XmlParserSettings#isResolveDtdURIs()} is set
   * @param sNotationName
   *        The name of the notation
   * @throws SAXException
   *         from the handler
   */
  default void unparsedEntityDecl (@NonNull final String sName,
                                   @Nullable final String sPublicID,
                                   @NonNull final String sSystemID,
                                   @NonNull final String sNotationName) throws SAXException
  {}

  /**
   * A notation declaration. Not called for a duplicate declaration of the same notation.
   *
   * @param sName
   *        The name of the notation
   * @param sPublicID
   *        The public ID. May be <code>null</code>.
   * @param sSystemID
   *        The system ID, made absolute if {@link XmlParserSettings#isResolveDtdURIs()} is set. May
   *        be <code>null</code>.
   * @throws SAXException
   *         from the handler
   */
  default void notationDecl (@NonNull final String sName,
                             @Nullable final String sPublicID,
                             @Nullable final String sSystemID) throws SAXException
  {}
}
