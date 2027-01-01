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
package com.helger.xmlparser.dom.compact;

import java.io.IOException;
import java.util.Arrays;
import java.util.IdentityHashMap;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.xml.sax.SAXException;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.DomBuildOptions;
import com.helger.xmlparser.dtd.Dtd;
import com.helger.xmlparser.dtd.DtdAttributeDecl;
import com.helger.xmlparser.dtd.DtdEntityDecl;
import com.helger.xmlparser.dtd.DtdNotationDecl;
import com.helger.xmlparser.dtd.EDtdAttributeType;
import com.helger.xmlparser.parser.XmlName;
import com.helger.xmlparser.parser.XmlScanner;

/**
 * Builds a {@link CompactDocument} from the token stream of the {@link XmlScanner}. Character data
 * and attribute values are copied from the scanner's buffers into the document's character store
 * without creating strings.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public final class CompactDomBuilder
{
  /** One name code per (XmlName, namespace URI) pair */
  @Immutable
  private static final class NameEntry
  {
    final String m_sURI;
    final int m_nCode;
    final NameEntry m_aNext;

    NameEntry (@Nullable final String sURI, final int nCode, @Nullable final NameEntry aNext)
    {
      m_sURI = sURI;
      m_nCode = nCode;
      m_aNext = aNext;
    }
  }

  private final boolean m_bNamespaceAware;
  private final boolean m_bIgnoreECW;
  private final boolean m_bExpandEntities;
  private final boolean m_bIgnoreComments;
  private final boolean m_bCoalescing;

  private CompactDocument m_aDoc;
  private Map <XmlName, NameEntry> m_aNameCodes;
  // stack of open parents and their last child
  private int [] m_aParents = new int [32];
  private int [] m_aLastChild = new int [32];
  private int m_nDepth;
  // the text node that following character data is appended to, -1 if none
  private int m_nPendingText;
  private boolean m_bInCData;

  /**
   * Constructor.
   *
   * @param aOptions
   *        The build options. Their values are copied, so later changes have no effect. May not be
   *        <code>null</code>.
   */
  public CompactDomBuilder (@NonNull final DomBuildOptions aOptions)
  {
    m_bNamespaceAware = aOptions.isNamespaceAware ();
    m_bIgnoreECW = aOptions.isIgnoringElementContentWhitespace ();
    m_bExpandEntities = aOptions.isExpandEntityReferences ();
    m_bIgnoreComments = aOptions.isIgnoringComments ();
    m_bCoalescing = aOptions.isCoalescing ();
  }

  private int _getNameCode (@NonNull final XmlName aName, @Nullable final String sURI)
  {
    // XmlName objects are interned by the scanner's symbol table and namespace URIs canonicalised,
    // so identity comparisons suffice. The same qualified name may be bound to different URIs in
    // different scopes, hence a list per name. In namespace aware mode "no namespace" is reported as
    // "", never null, so these entries do not mix with the null-URI ones of _getPlainNameCode
    final NameEntry aHead = m_aNameCodes.get (aName);
    for (NameEntry e = aHead; e != null; e = e.m_aNext)
      if (e.m_sURI == sURI)
        return e.m_nCode;
    final CompactName aCN;
    if (m_bNamespaceAware)
      aCN = new CompactName (aName.getQName (),
                             aName.hasPrefix () ? aName.getPrefix () : null,
                             aName.getLocalName (),
                             sURI == null || sURI.isEmpty () ? null : sURI);
    else
      aCN = new CompactName (aName.getQName (), null, null, null);
    final int nCode = m_aDoc.addName (aCN);
    m_aNameCodes.put (aName, new NameEntry (sURI, nCode, aHead));
    return nCode;
  }

  private int _getPlainNameCode (@NonNull final XmlName aName)
  {
    final NameEntry aHead = m_aNameCodes.get (aName);
    for (NameEntry e = aHead; e != null; e = e.m_aNext)
      if (e.m_sURI == null)
        return e.m_nCode;
    final int nCode = m_aDoc.addName (new CompactName (aName.getQName (), null, null, null));
    m_aNameCodes.put (aName, new NameEntry (null, nCode, aHead));
    return nCode;
  }

  /**
   * Ends the pending text node. A text node of only newlines followed by only spaces or only tabs
   * (indentation) is stored as a code in its alpha value instead of in the character store, if its
   * characters are the last ones of the store.
   */
  private void _endPendingText ()
  {
    final int nIndex = m_nPendingText;
    if (nIndex < 0)
      return;
    m_nPendingText = -1;
    final CompactDocument aDoc = m_aDoc;
    if ((aDoc.m_aKind[nIndex] & CompactDocument.KIND_MASK) != CompactDocument.K_TEXT)
      return;
    final int nStart = aDoc.m_aAlpha[nIndex];
    final int nLen = aDoc.m_aBeta[nIndex];
    // only the characters appended last can be given back to the store
    if (nLen == 0 || nStart + nLen != aDoc.getCharLength ())
      return;
    int nNewlines = 0;
    while (nNewlines < nLen && aDoc.getChar (nStart + nNewlines) == '\n')
      nNewlines++;
    final char cIndent = nNewlines < nLen ? aDoc.getChar (nStart + nNewlines) : ' ';
    if (cIndent != ' ' && cIndent != '\t')
      return;
    for (int i = nStart + nNewlines + 1; i < nStart + nLen; i++)
      if (aDoc.getChar (i) != cIndent)
        return;
    // the code is the number of newlines shifted left by one: keep it clear of an int overflow
    if (nNewlines >= 1 << 29)
      return;
    aDoc.m_aAlpha[nIndex] = CompactDocument.getInlineWhitespaceAlpha (nNewlines, cIndent == '\t');
    aDoc.truncateChars (nStart);
  }

  private int _addChild (final byte nKind, final int nAlpha, final int nBeta)
  {
    // a new sibling ends the pending text node. Callers that append characters for the new node
    // end it themselves before that, while the pending text is still at the end of the store
    _endPendingText ();
    // the next link of the new node stays -1 until a sibling follows or _pop links it to the parent
    final int nIndex = m_aDoc.addNode (nKind, nAlpha, nBeta);
    final int nPrev = m_aLastChild[m_nDepth];
    if (nPrev >= 0)
      m_aDoc.m_aNext[nPrev] = nIndex;
    else
    {
      // the first child: it is the next index after the parent
      m_aDoc.m_aKind[m_aParents[m_nDepth]] |= CompactDocument.FLAG_HAS_CHILDREN;
    }
    m_aLastChild[m_nDepth] = nIndex;
    return nIndex;
  }

  private void _push (final int nIndex)
  {
    m_nDepth++;
    if (m_nDepth == m_aParents.length)
    {
      m_aParents = Arrays.copyOf (m_aParents, m_nDepth * 2);
      m_aLastChild = Arrays.copyOf (m_aLastChild, m_nDepth * 2);
    }
    m_aParents[m_nDepth] = nIndex;
    m_aLastChild[m_nDepth] = -1;
  }

  /**
   * Closes the current parent: the next link of its last child points back to it.
   */
  private void _pop ()
  {
    _endPendingText ();
    final int nLast = m_aLastChild[m_nDepth];
    if (nLast >= 0)
      m_aDoc.m_aNext[nLast] = -1 - m_aParents[m_nDepth];
    m_nDepth--;
  }

  private void _startElement (@NonNull final XmlScanner aScanner)
  {
    // before the attribute values go to the character store
    _endPendingText ();
    final int nName = _getNameCode (aScanner.getElementName (), m_bNamespaceAware ? aScanner.getElementURI () : null);
    final int nAttrCount = aScanner.getAttributeCount ();
    final int nFirstAttr = m_aDoc.m_nAttrSize;
    if (nAttrCount > 0)
    {
      final char [] aValues = aScanner.getAttributeValueBuffer ();
      for (int i = 0; i < nAttrCount; i++)
      {
        final int nAttrName = _getNameCode (aScanner.getAttributeName (i), m_bNamespaceAware ? aScanner.getAttributeURI (i) : null);
        final int nLen = aScanner.getAttributeValueLength (i);
        final int nStart = m_aDoc.appendChars (aValues, aScanner.getAttributeValueStart (i), nLen);
        byte nFlags = 0;
        if (aScanner.isAttributeSpecified (i))
          nFlags |= CompactDocument.ATTR_SPECIFIED;
        final DtdAttributeDecl aDecl = aScanner.getAttributeDecl (i);
        if (aDecl != null && aDecl.getType () == EDtdAttributeType.ID)
          nFlags |= CompactDocument.ATTR_ID;
        if (i == nAttrCount - 1)
          nFlags |= CompactDocument.ATTR_LAST;
        m_aDoc.addAttribute (nAttrName, nStart, nLen, nFlags);
      }
    }
    final int nIndex = _addChild (CompactDocument.K_ELEMENT, nAttrCount > 0 ? nFirstAttr : -1, nName);
    _push (nIndex);
  }

  private void _characters (@NonNull final XmlScanner aScanner)
  {
    final boolean bIgnorable = aScanner.isIgnorableWhitespace ();
    if (bIgnorable && m_bIgnoreECW)
      return;
    final int nLen = aScanner.getTextLength ();
    if (nLen == 0)
      return;
    final boolean bCData = m_bInCData && !m_bCoalescing;
    final int nStart = m_aDoc.appendChars (aScanner.getTextBuffer (), aScanner.getTextStart (), nLen);
    if (m_nPendingText >= 0)
    {
      // contiguous in the character store, as everything else appended to it ends the pending
      // text first: extend the pending node. Several chunks (buffer ends, entity boundaries
      // when expanding, ignored comments) so become one text node
      m_aDoc.m_aBeta[m_nPendingText] += nLen;
      if (!bIgnorable)
        m_aDoc.m_aKind[m_nPendingText] &= (byte) ~CompactDocument.FLAG_ECW;
      return;
    }
    byte nKind = bCData ? CompactDocument.K_CDATA : CompactDocument.K_TEXT;
    if (bIgnorable && !bCData)
      nKind |= CompactDocument.FLAG_ECW;
    final int nIndex = _addChild (nKind, nStart, nLen);
    m_nPendingText = nIndex;
  }

  private void _doctype (@NonNull final XmlScanner aScanner)
  {
    final Dtd aDtd = aScanner.getDtd ();
    if (aDtd == null)
      return;
    final int nIndex = _addChild (CompactDocument.K_DOCUMENT_TYPE, -1, -1);
    final CompactDocumentType aDT = new CompactDocumentType (m_aDoc,
                                                             nIndex,
                                                             aDtd.getName ().getQName (),
                                                             aDtd.getPublicID (),
                                                             aDtd.getSystemID (),
                                                             aDtd.getInternalSubset ());
    for (final DtdEntityDecl aDecl : aDtd.getGeneralEntities ())
      aDT.addEntity (new CompactEntity (m_aDoc, aDecl.getName (), aDecl.getPublicID (), aDecl.getSystemID (), aDecl.getNotation ()));
    for (final DtdNotationDecl aDecl : aDtd.getNotations ())
      aDT.addNotation (new CompactNotation (m_aDoc, aDecl.getName (), aDecl.getPublicID (), aDecl.getSystemID ()));
    m_aDoc.m_aDoctype = aDT;
  }

  /**
   * Builds the document. The scanner must be positioned at the start (after
   * {@link XmlScanner#setInput(org.xml.sax.InputSource)}).
   *
   * @param aScanner
   *        The scanner. For namespace aware documents it must report namespace declarations as
   *        attributes in the xmlns namespace; for entity reference nodes it must report entity
   *        boundaries.
   * @param sDocumentURI
   *        The document URI. May be <code>null</code>.
   * @return The finished document
   * @throws IOException
   *         on read error
   * @throws SAXException
   *         on parse error
   */
  @NonNull
  public CompactDocument build (@NonNull final XmlScanner aScanner, @Nullable final String sDocumentURI) throws IOException,
                                                                                                         SAXException
  {
    m_aDoc = new CompactDocument (256, 1024);
    m_aNameCodes = new IdentityHashMap <> ();
    m_nDepth = 0;
    m_aParents[0] = 0;
    m_aLastChild[0] = -1;
    m_nPendingText = -1;
    m_bInCData = false;
    try
    {
      while (true)
      {
        switch (aScanner.next ())
        {
          case XmlScanner.START_ELEMENT:
            _startElement (aScanner);
            break;
          case XmlScanner.END_ELEMENT:
            _pop ();
            break;
          case XmlScanner.CHARACTERS:
            _characters (aScanner);
            break;
          case XmlScanner.COMMENT:
            if (!m_bIgnoreComments)
            {
              // before the comment text goes to the character store
              _endPendingText ();
              final int nLen = aScanner.getTextLength ();
              final int nStart = m_aDoc.appendChars (aScanner.getTextBuffer (), aScanner.getTextStart (), nLen);
              _addChild (CompactDocument.K_COMMENT, nStart, nLen);
            }
            break;
          case XmlScanner.PROCESSING_INSTRUCTION:
          {
            // before the PI data goes to the character store
            _endPendingText ();
            final String sData = aScanner.getPIData ();
            final int nStart = m_aDoc.appendChars (sData.toCharArray (), 0, sData.length ());
            final int nIndex = _addChild (CompactDocument.K_PI, nStart, _getPlainNameCode (aScanner.getPITarget ()));
            // beta holds the target name, so the data length goes to the side table
            m_aDoc.addProcessingInstructionLength (nIndex, sData.length ());
            break;
          }
          case XmlScanner.START_CDATA:
            m_bInCData = true;
            if (!m_bCoalescing)
            {
              // the node exists even for an empty section; its chunks extend it
              _endPendingText ();
              m_nPendingText = _addChild (CompactDocument.K_CDATA, m_aDoc.getCharLength (), 0);
            }
            else
              // coalescing: the section's content joins the preceding text node, if any
              if (m_nPendingText < 0)
                m_nPendingText = _addChild (CompactDocument.K_TEXT, m_aDoc.getCharLength (), 0);
            break;
          case XmlScanner.END_CDATA:
            m_bInCData = false;
            if (!m_bCoalescing)
              _endPendingText ();
            break;
          case XmlScanner.DOCTYPE:
            _doctype (aScanner);
            break;
          case XmlScanner.START_ENTITY:
            if (!m_bExpandEntities)
            {
              // the replacement content becomes the children of the entity reference node
              final String sName = aScanner.getEntityName ();
              final int nIndex = _addChild (CompactDocument.K_ENTITY_REFERENCE,
                                            -1,
                                            _getPlainNameCode (aScanner.getSymbolTable ().lookup (sName)));
              _push (nIndex);
            }
            break;
          case XmlScanner.END_ENTITY:
            if (!m_bExpandEntities)
              _pop ();
            break;
          case XmlScanner.SKIPPED_ENTITY:
            _addChild (CompactDocument.K_ENTITY_REFERENCE, -1, _getPlainNameCode (aScanner.getSymbolTable ().lookup (aScanner.getEntityName ())));
            break;
          case XmlScanner.END_DOCUMENT:
          {
            _endPendingText ();
            final CompactDocument aDoc = m_aDoc;
            aDoc.m_sDocumentURI = sDocumentURI;
            aDoc.m_sXmlVersion = "1.1".equals (aScanner.getXMLVersion ()) ? "1.1" : "1.0";
            aDoc.m_bXmlStandalone = aScanner.isStandalone ();
            aDoc.m_sInputEncoding = aScanner.getDocumentEncoding ();
            aDoc.m_sXmlEncoding = aScanner.getDeclaredEncoding ();
            aDoc.finish ();
            return aDoc;
          }
          default:
            throw new IllegalStateException ("Unexpected token");
        }
      }
    }
    finally
    {
      m_aDoc = null;
      m_aNameCodes = null;
    }
  }
}
