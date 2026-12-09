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

import javax.xml.XMLConstants;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.DOMException;

import com.helger.annotation.concurrent.Immutable;

/**
 * Internal helpers of the fast DOM: exception creation and constants.
 *
 * @author Philip Helger
 */
@Immutable
final class FastDomHelper
{
  static final String XML_NS_URI = XMLConstants.XML_NS_URI;
  static final String XMLNS_NS_URI = XMLConstants.XMLNS_ATTRIBUTE_NS_URI;

  private FastDomHelper ()
  {}

  @NonNull
  static DOMException ex (final short nCode, @NonNull final String sMsg)
  {
    return new DOMException (nCode, sMsg);
  }

  @NonNull
  static DOMException noModification ()
  {
    return ex (DOMException.NO_MODIFICATION_ALLOWED_ERR, "The node is read-only");
  }

  @NonNull
  static DOMException hierarchy (@NonNull final String sMsg)
  {
    return ex (DOMException.HIERARCHY_REQUEST_ERR, sMsg);
  }

  @NonNull
  static DOMException notFound (@NonNull final String sMsg)
  {
    return ex (DOMException.NOT_FOUND_ERR, sMsg);
  }

  @NonNull
  static DOMException wrongDocument ()
  {
    return ex (DOMException.WRONG_DOCUMENT_ERR, "The node is used in a different document than the one that created it");
  }

  @NonNull
  static DOMException namespace (@NonNull final String sMsg)
  {
    return ex (DOMException.NAMESPACE_ERR, sMsg);
  }

  @NonNull
  static DOMException invalidCharacter (@Nullable final String sName)
  {
    return ex (DOMException.INVALID_CHARACTER_ERR, "The name '" + sName + "' contains an invalid character");
  }

  @NonNull
  static DOMException indexSize ()
  {
    return ex (DOMException.INDEX_SIZE_ERR, "The index or size is out of range");
  }

  @NonNull
  static DOMException notSupported (@NonNull final String sMsg)
  {
    return ex (DOMException.NOT_SUPPORTED_ERR, sMsg);
  }

  @Nullable
  static String emptyToNull (@Nullable final String s)
  {
    return s == null || s.isEmpty () ? null : s;
  }
}
