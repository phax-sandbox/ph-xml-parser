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

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Entity;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.Notation;
import org.w3c.dom.ProcessingInstruction;
import org.w3c.dom.Text;
import org.w3c.dom.UserDataHandler;

import com.helger.annotation.concurrent.Immutable;
import com.helger.xmlparser.dom.IUserDataHandlerSource;

/**
 * Copies nodes of any DOM implementation into a fast DOM document (cloneNode and importNode). The
 * subtree is walked iteratively.
 *
 * @author Philip Helger
 */
@Immutable
final class FastNodeCopier
{
  private FastNodeCopier ()
  {}

  @NonNull
  private static FastName _copyName (@NonNull final Node aSrc, @NonNull final FastDocument aTarget)
  {
    // FastName is immutable and independent of the document, so it can be shared
    if (aSrc instanceof final FastElement aElement)
      return aElement.m_aName;
    if (aSrc instanceof final FastAttr aAttr)
      return aAttr.m_aName;
    final String sLocalName = aSrc.getLocalName ();
    if (sLocalName == null)
      return aTarget.getOrCreateName (aSrc.getNodeName ());
    return aTarget.getOrCreateName (FastDomHelper.emptyToNull (aSrc.getNamespaceURI ()),
                                    aSrc.getNodeName (),
                                    FastDomHelper.emptyToNull (aSrc.getPrefix ()),
                                    sLocalName);
  }

  private static void _notify (@NonNull final Node aSrc, @NonNull final AbstractFastNode aDst, final short nOperation)
  {
    // the source may be of the other flavour (a compact node imported into a fast document)
    if (nOperation != 0 && aSrc instanceof final IUserDataHandlerSource aHandlerSrc)
      aHandlerSrc.callUserDataHandlers (aDst, nOperation);
  }

  @NonNull
  private static String _nonNull (@Nullable final String s)
  {
    return s == null ? "" : s;
  }

  @NonNull
  private static FastAttr _copyAttr (@NonNull final Attr aSrc,
                                     @NonNull final FastDocument aTarget,
                                     final boolean bSpecified,
                                     final short nOperation)
  {
    final FastAttr ret = new FastAttr (aTarget, _copyName (aSrc, aTarget), _nonNull (aSrc.getValue ()));
    int nFlags = bSpecified ? AbstractFastNode.F_SPECIFIED : 0;
    // The ID property and the DTD type belong to the source document and are not imported
    if (nOperation != UserDataHandler.NODE_IMPORTED)
    {
      if (aSrc instanceof final FastAttr aFastSrc)
        nFlags |= aFastSrc.m_nFlags & (AbstractFastNode.F_ID | AbstractFastNode.ATTR_TYPE_MASK);
      else
        if (aSrc.isId ())
          nFlags |= AbstractFastNode.F_ID;
    }
    ret.m_nFlags = (short) nFlags;
    _notify (aSrc, ret, nOperation);
    return ret;
  }

  @NonNull
  private static AbstractFastNode _shallowCopy (@NonNull final Node aSrc,
                                                @Nullable final FastDocument aTarget,
                                                final short nOperation)
  {
    final boolean bImport = nOperation == UserDataHandler.NODE_IMPORTED;
    final AbstractFastNode ret;
    switch (aSrc.getNodeType ())
    {
      case Node.ELEMENT_NODE:
      {
        final FastElement aElement = new FastElement (aTarget, _copyName (aSrc, aTarget));
        final NamedNodeMap aAttrs = aSrc.getAttributes ();
        final int nCount = aAttrs == null ? 0 : aAttrs.getLength ();
        aElement.internalReserveAttributes (nCount);
        for (int i = 0; i < nCount; i++)
        {
          final Attr aAttr = (Attr) aAttrs.item (i);
          final boolean bSpecified = aAttr.getSpecified ();
          // importNode only takes the specified attributes
          if (bSpecified || !bImport)
            aElement.addAttr (_copyAttr (aAttr, aTarget, bSpecified, nOperation));
        }
        // An imported element gets the defaults of the DTD of the target document
        if (bImport)
          aElement.applyDefaultAttributes ();
        ret = aElement;
        break;
      }
      case Node.ATTRIBUTE_NODE:
        // A directly cloned or imported attribute is always specified
        return _copyAttr ((Attr) aSrc, aTarget, true, nOperation);
      case Node.TEXT_NODE:
      {
        final FastText aText = new FastText (aTarget, _nonNull (aSrc.getNodeValue ()));
        if (((Text) aSrc).isElementContentWhitespace ())
          aText.internalSetElementContentWhitespace (true);
        ret = aText;
        break;
      }
      case Node.CDATA_SECTION_NODE:
        ret = new FastCDATASection (aTarget, _nonNull (aSrc.getNodeValue ()));
        break;
      case Node.COMMENT_NODE:
        ret = new FastComment (aTarget, _nonNull (aSrc.getNodeValue ()));
        break;
      case Node.PROCESSING_INSTRUCTION_NODE:
      {
        final ProcessingInstruction aPI = (ProcessingInstruction) aSrc;
        ret = new FastProcessingInstruction (aTarget, aPI.getTarget (), _nonNull (aPI.getData ()));
        break;
      }
      case Node.ENTITY_REFERENCE_NODE:
      {
        final FastEntityReference aRef = new FastEntityReference (aTarget, aSrc.getNodeName ());
        // An imported reference is filled from the DTD of the target document instead
        if (!bImport && aSrc instanceof FastEntityReference)
        {
          // Clone: copy the children of the source
          for (Node aChild = aSrc.getFirstChild (); aChild != null; aChild = aChild.getNextSibling ())
            aRef.linkBefore (copy (aChild, aTarget, true, nOperation), null);
          aRef.internalSetReadOnly (true);
        }
        else
          aTarget.fillEntityReference (aRef);
        ret = aRef;
        break;
      }
      case Node.ENTITY_NODE:
      {
        final Entity aEntity = (Entity) aSrc;
        ret = new FastEntity (aTarget,
                              aEntity.getNodeName (),
                              aEntity.getPublicId (),
                              aEntity.getSystemId (),
                              aEntity.getNotationName ());
        break;
      }
      case Node.NOTATION_NODE:
      {
        final Notation aNotation = (Notation) aSrc;
        ret = new FastNotation (aTarget, aNotation.getNodeName (), aNotation.getPublicId (), aNotation.getSystemId ());
        // Notations have no children: the node itself is enough
        ret.internalSetReadOnly (false);
        break;
      }
      case Node.DOCUMENT_FRAGMENT_NODE:
        ret = new FastDocumentFragment (aTarget);
        break;
      case Node.DOCUMENT_TYPE_NODE:
      {
        final DocumentType aDocType = (DocumentType) aSrc;
        final FastDocumentType aCopy = new FastDocumentType (aTarget,
                                                             aDocType.getName (),
                                                             aDocType.getPublicId (),
                                                             aDocType.getSystemId (),
                                                             aDocType.getInternalSubset ());
        final NamedNodeMap aEntities = aDocType.getEntities ();
        if (aEntities != null)
          for (int i = 0; i < aEntities.getLength (); i++)
            aCopy.internalAddEntity ((FastEntity) copy (aEntities.item (i), aTarget, true, nOperation));
        final NamedNodeMap aNotations = aDocType.getNotations ();
        if (aNotations != null)
          for (int i = 0; i < aNotations.getLength (); i++)
            aCopy.internalAddNotation ((FastNotation) copy (aNotations.item (i), aTarget, true, nOperation));
        ret = aCopy;
        break;
      }
      default:
        throw FastDomHelper.notSupported ("Nodes of type " + aSrc.getNodeType () + " cannot be copied");
    }
    _notify (aSrc, ret, nOperation);
    return ret;
  }

  /**
   * Copies a node.
   *
   * @param aSrc
   *        The node to copy (of any DOM implementation). May not be <code>null</code>.
   * @param aTarget
   *        The document of the copy
   * @param bDeep
   *        <code>true</code> to copy the subtree
   * @param nOperation
   *        {@link UserDataHandler#NODE_CLONED}, {@link UserDataHandler#NODE_IMPORTED} or 0 for an
   *        internal copy without user data notification (cloning semantics)
   * @return The copy. Never <code>null</code>.
   */
  @NonNull
  static AbstractFastNode copy (@NonNull final Node aSrc,
                                @Nullable final FastDocument aTarget,
                                final boolean bDeep,
                                final short nOperation)
  {
    final AbstractFastNode aRoot = _shallowCopy (aSrc, aTarget, nOperation);
    final short nType = aSrc.getNodeType ();
    // Attributes are copied by value and entity references are filled in _shallowCopy: neither
    // has children to walk here
    if (bDeep && aRoot instanceof AbstractFastParentNode && nType != Node.ATTRIBUTE_NODE && nType != Node.ENTITY_REFERENCE_NODE)
    {
      // Iterative walk over the source; aTargetParent follows it in the copy
      AbstractFastParentNode aTargetParent = (AbstractFastParentNode) aRoot;
      Node aCur = aSrc.getFirstChild ();
      while (aCur != null)
      {
        final AbstractFastNode aCopy = _shallowCopy (aCur, aTarget, nOperation);
        aTargetParent.linkBefore (aCopy, null);
        if (aCur.getNodeType () != Node.ENTITY_REFERENCE_NODE)
        {
          final Node aChild = aCur.getFirstChild ();
          if (aChild != null)
          {
            aTargetParent = (AbstractFastParentNode) aCopy;
            aCur = aChild;
            continue;
          }
        }
        Node aNext = aCur.getNextSibling ();
        while (aNext == null)
        {
          aCur = aCur.getParentNode ();
          if (aCur == null || aCur == aSrc)
            break;
          aTargetParent = aTargetParent.getFastParent ();
          aNext = aCur.getNextSibling ();
        }
        aCur = aNext;
      }
    }
    // Only after the children are linked: an entity and its content are read-only
    if (nType == Node.ENTITY_NODE)
      aRoot.internalSetReadOnly (true);
    return aRoot;
  }
}
