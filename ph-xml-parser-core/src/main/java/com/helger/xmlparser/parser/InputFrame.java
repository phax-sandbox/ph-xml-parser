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

import java.io.Reader;

import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dtd.DtdEntityDecl;

/**
 * One entry of the entity stack of the scanner: the document entity, the external DTD subset or an
 * entity being expanded. While a frame is the current one, its buffer state lives in the fields of
 * the scanner; the frame holds it only while another frame is on top of it.
 *
 * @author Philip Helger
 */
@NotThreadSafe
final class InputFrame
{
  InputFrame m_aParent;
  // null for an internal entity: its buffer is the replacement text
  Reader m_aReader;
  char [] m_aBuf;
  int m_nPos;
  int m_nEnd;
  boolean m_bEOF;
  int m_nLine = 1;
  int m_nLineStart;
  // null for the document entity and the external subset
  DtdEntityDecl m_aEntity;
  // the name as reported to SAX (with '%' for parameter entities, "[dtd]" for the external subset)
  String m_sReportName;
  // read from a resource (document entity, external subset, external entity)
  boolean m_bExternal;
  // in the external subset or an external parameter entity, directly or nested
  boolean m_bInExternalSubset;
  String m_sPublicID;
  String m_sSystemID;
  String m_sBaseURI;
  String m_sEncoding;
  String m_sVersion;
  // element depth when a general entity in content was started
  int m_nElementDepth;
  // number of frames below this one
  int m_nDepth;
  // the entity start was reported, so its end must be reported
  boolean m_bReported;
  // the frame is a parameter entity referenced between declarations (not inside one)
  boolean m_bBetweenDecls;
  // XML 1.1 document: fill () normalises the line ends of XML 1.1 (set after the XML or text
  // declaration of the entity)
  boolean m_bXml11LineEnds;
  // the last character normalised by fill () was a CR, so an LF or NEL directly after it is dropped
  boolean m_bXml11AfterCR;
}
