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
  default void startDTD (@NonNull final String sName,
                         @Nullable final String sPublicID,
                         @Nullable final String sSystemID) throws SAXException
  {}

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

  default void endEntity (@NonNull final String sName) throws SAXException
  {}

  default void comment (final char @NonNull [] aBuf, final int nOfs, final int nLen) throws SAXException
  {}

  default void processingInstruction (@NonNull final String sTarget, @NonNull final String sData) throws SAXException
  {}

  default void elementDecl (@NonNull final String sName, @NonNull final String sModel) throws SAXException
  {}

  default void attributeDecl (@NonNull final String sElementName,
                              @NonNull final String sAttrName,
                              @NonNull final String sType,
                              @Nullable final String sMode,
                              @Nullable final String sValue) throws SAXException
  {}

  default void internalEntityDecl (@NonNull final String sName, @NonNull final String sValue) throws SAXException
  {}

  default void externalEntityDecl (@NonNull final String sName,
                                   @Nullable final String sPublicID,
                                   @NonNull final String sSystemID) throws SAXException
  {}

  default void unparsedEntityDecl (@NonNull final String sName,
                                   @Nullable final String sPublicID,
                                   @NonNull final String sSystemID,
                                   @NonNull final String sNotationName) throws SAXException
  {}

  default void notationDecl (@NonNull final String sName,
                             @Nullable final String sPublicID,
                             @Nullable final String sSystemID) throws SAXException
  {}
}
