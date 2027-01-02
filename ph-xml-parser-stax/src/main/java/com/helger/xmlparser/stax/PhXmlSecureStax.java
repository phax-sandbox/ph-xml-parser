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

import javax.xml.XMLConstants;
import javax.xml.stream.XMLInputFactory;

import org.jspecify.annotations.NonNull;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Preconfigured StAX input factories for untrusted documents, following the OWASP "XML External
 * Entity Prevention Cheat Sheet":
 * <ul>
 * <li>no DTD support ({@link XMLInputFactory#SUPPORT_DTD} <code>false</code>): a DOCTYPE is
 * reported as DTD event, but not processed, so a reference to an entity it declares is an error.
 * The variant with <code>bAllowDoctype</code> processes the internal subset, but never reads
 * anything external;</li>
 * <li>no external entities, no external DTD subset and no external parameter entities
 * ({@link XMLInputFactory#IS_SUPPORTING_EXTERNAL_ENTITIES},
 * {@link PhXmlXMLInputFactory#PROPERTY_IGNORE_EXTERNAL_DTD},
 * {@link PhXmlXMLInputFactory#PROPERTY_EXTERNAL_PARAMETER_ENTITIES}), and no access to external
 * DTDs ({@link XMLConstants#ACCESS_EXTERNAL_DTD} empty);</li>
 * <li>the limits on entity expansions (billion laughs), entity sizes, attributes, element depth and
 * name length;</li>
 * <li>namespace processing on, not validating.</li>
 * </ul>
 * Switching on validation reads the external DTD subset and external parameter entities whatever
 * the properties say (as with SAX); the access property still refuses them.
 *
 * @author Philip Helger
 * @since 0.9.1
 */
@Immutable
public final class PhXmlSecureStax
{
  private PhXmlSecureStax ()
  {}

  /**
   * @return A new namespace aware StAX input factory of the fast flavour without DTD support that
   *         reads nothing external. Never <code>null</code>.
   */
  @NonNull
  public static XMLInputFactory newXMLInputFactory ()
  {
    return newXMLInputFactory (EParserFlavour.FAST, false);
  }

  /**
   * @param eFlavour
   *        The parser flavour. May not be <code>null</code>.
   * @param bAllowDoctype
   *        <code>true</code> to process the internal DTD subset (nothing external is read),
   *        <code>false</code> for no DTD support
   * @return A new namespace aware StAX input factory that reads nothing external. Never
   *         <code>null</code>.
   */
  @NonNull
  public static XMLInputFactory newXMLInputFactory (@NonNull final EParserFlavour eFlavour, final boolean bAllowDoctype)
  {
    final PhXmlXMLInputFactory ret = new PhXmlXMLInputFactory (eFlavour);
    ret.setProperty (XMLInputFactory.IS_NAMESPACE_AWARE, Boolean.TRUE);
    ret.setProperty (XMLInputFactory.IS_VALIDATING, Boolean.FALSE);
    ret.setProperty (XMLInputFactory.SUPPORT_DTD, Boolean.valueOf (bAllowDoctype));
    ret.setProperty (XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, Boolean.FALSE);
    ret.setProperty (PhXmlXMLInputFactory.PROPERTY_IGNORE_EXTERNAL_DTD, Boolean.TRUE);
    ret.setProperty (PhXmlXMLInputFactory.PROPERTY_EXTERNAL_PARAMETER_ENTITIES, Boolean.FALSE);
    ret.setProperty (XMLConstants.ACCESS_EXTERNAL_DTD, "");
    return ret;
  }
}
