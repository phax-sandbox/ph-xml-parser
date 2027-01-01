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

import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.w3c.dom.Attr;
import org.w3c.dom.CDATASection;
import org.w3c.dom.Comment;
import org.w3c.dom.DOMConfiguration;
import org.w3c.dom.DOMImplementation;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentFragment;
import org.w3c.dom.DocumentType;
import org.w3c.dom.Element;
import org.w3c.dom.EntityReference;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.w3c.dom.ProcessingInstruction;
import org.w3c.dom.Text;
import org.w3c.dom.UserDataHandler;

import com.helger.annotation.concurrent.Immutable;
import com.helger.annotation.concurrent.NotThreadSafe;
import com.helger.xmlparser.dom.DomUriHelper;
import com.helger.xmlparser.parser.EXmlNameRules;
import com.helger.xmlparser.parser.XmlChars;

/**
 * The document of the fast DOM. Besides the W3C API it offers internal fast-path methods (prefixed
 * <code>internal</code>) for tree builders that skip all checks, and a cache of shared
 * {@link FastName} objects.
 *
 * @author Philip Helger
 */
@NotThreadSafe
public class FastDocument extends AbstractFastParentNode implements Document
{
  /**
   * An attribute default value declared in the DTD. Used to restore removed attributes and to add
   * default attributes to newly created elements.
   *
   * @author Philip Helger
   */
  @Immutable
  public static final class DefaultAttribute
  {
    private final String m_sQName;
    private final String m_sNamespaceURI;
    private final String m_sValue;
    private final boolean m_bIsId;

    /**
     * @param sQName
     *        Qualified attribute name. May not be <code>null</code>.
     * @param sNamespaceURI
     *        Namespace URI if known, <code>null</code> to resolve the prefix in scope of the element
     *        on use.
     * @param sValue
     *        Default value. May not be <code>null</code>.
     * @param bIsId
     *        <code>true</code> if the attribute is of type ID
     */
    public DefaultAttribute (@NonNull final String sQName,
                             @Nullable final String sNamespaceURI,
                             @NonNull final String sValue,
                             final boolean bIsId)
    {
      m_sQName = sQName;
      m_sNamespaceURI = sNamespaceURI;
      m_sValue = sValue;
      m_bIsId = bIsId;
    }

    /**
     * @return The qualified attribute name. Never <code>null</code>.
     */
    @NonNull
    public String getQName ()
    {
      return m_sQName;
    }

    /**
     * @return The namespace URI if known, <code>null</code> if the prefix is resolved in scope of the
     *         element on use.
     */
    @Nullable
    public String getNamespaceURI ()
    {
      return m_sNamespaceURI;
    }

    /**
     * @return The default value. Never <code>null</code>.
     */
    @NonNull
    public String getValue ()
    {
      return m_sValue;
    }

    /**
     * @return <code>true</code> if the attribute is of type ID
     */
    public boolean isId ()
    {
      return m_bIsId;
    }
  }

  /** Modification counter of the whole document (structure, names and values) */
  int m_nModCount;
  // NodeList.item cache
  AbstractFastParentNode m_aIdxParent;
  AbstractFastNode m_aIdxNode;
  int m_nIdxIndex;
  int m_nIdxModCount;
  // NodeList.getLength cache
  AbstractFastParentNode m_aLenParent;
  int m_nLen;
  int m_nLenModCount;

  // One shared immutable FastName per distinct name, so nodes only hold a reference; an array only
  // when the same qualified name occurs with different namespace URIs or namespace awareness
  // qualified name to FastName or FastName[]
  private final HashMap <String, Object> m_aNames = new HashMap <> ();
  private IdentityHashMap <AbstractFastNode, Map <String, FastUserData>> m_aUserData;
  private Map <String, List <DefaultAttribute>> m_aDefaultAttrs;
  private HashMap <String, FastElement> m_aIDMap;
  private int m_nIDMapModCount;
  private FastDOMConfiguration m_aDomConfig;

  private String m_sXmlVersion = "1.0";
  private boolean m_bXmlStandalone;
  private String m_sXmlEncoding;
  private String m_sInputEncoding;
  private String m_sDocumentURI;
  boolean m_bStrictErrorChecking = true;

  /**
   * Constructor for an empty document.
   */
  public FastDocument ()
  {
    // The document owns itself; m_aOwner stays null
    super (null);
    m_aDoc = this;
  }

  @Override
  boolean isAllowedChildType (final short nType)
  {
    switch (nType)
    {
      case Node.ELEMENT_NODE:
      case Node.PROCESSING_INSTRUCTION_NODE:
      case Node.COMMENT_NODE:
      case Node.DOCUMENT_TYPE_NODE:
        return true;
      default:
        return false;
    }
  }

  @Override
  void checkNewChild (@NonNull final AbstractFastNode aNew, @Nullable final AbstractFastNode aReplaced)
  {
    int nNewElements = 0;
    int nNewDoctypes = 0;
    if (aNew.getNodeType () == Node.DOCUMENT_FRAGMENT_NODE)
    {
      for (AbstractFastNode aChild = ((AbstractFastParentNode) aNew).m_aFirstChild; aChild != null; aChild = aChild.m_aNext)
      {
        final short nType = aChild.getNodeType ();
        if (nType == Node.ELEMENT_NODE)
          nNewElements++;
        else
          if (nType == Node.DOCUMENT_TYPE_NODE)
            nNewDoctypes++;
      }
    }
    else
    {
      final short nType = aNew.getNodeType ();
      if (nType == Node.ELEMENT_NODE)
        nNewElements++;
      else
        if (nType == Node.DOCUMENT_TYPE_NODE)
          nNewDoctypes++;
    }
    if (nNewElements == 0 && nNewDoctypes == 0)
      return;
    // aNew may already be a child (it is moved) and aReplaced goes away: count neither twice
    for (AbstractFastNode aChild = m_aFirstChild; aChild != null; aChild = aChild.m_aNext)
      if (aChild != aReplaced && aChild != aNew)
      {
        final short nType = aChild.getNodeType ();
        if (nType == Node.ELEMENT_NODE)
          nNewElements++;
        else
          if (nType == Node.DOCUMENT_TYPE_NODE)
            nNewDoctypes++;
      }
    if (nNewElements > 1)
      throw FastDomHelper.hierarchy ("A document may only have one document element");
    if (nNewDoctypes > 1)
      throw FastDomHelper.hierarchy ("A document may only have one document type");
  }

  /**
   * @param aNode
   *        The node
   * @param bCreate
   *        <code>true</code> to create the map
   * @return The user data map of the node. May be <code>null</code> if bCreate is
   *         <code>false</code>.
   */
  @Nullable
  final Map <String, FastUserData> getUserDataMapOf (@NonNull final AbstractFastNode aNode, final boolean bCreate)
  {
    if (m_aUserData == null)
    {
      if (!bCreate)
        return null;
      m_aUserData = new IdentityHashMap <> ();
    }
    Map <String, FastUserData> ret = m_aUserData.get (aNode);
    if (ret == null && bCreate)
    {
      ret = new LinkedHashMap <> ();
      m_aUserData.put (aNode, ret);
    }
    return ret;
  }

  /**
   * Moves the user data of a node into another document.
   *
   * @param aNode
   *        The node
   * @param aTarget
   *        The new document
   */
  final void moveUserData (@NonNull final AbstractFastNode aNode, @NonNull final FastDocument aTarget)
  {
    if (m_aUserData == null)
      return;
    // The map is keyed by node: an adopted node would otherwise keep its data in the old document
    final Map <String, FastUserData> aMap = m_aUserData.remove (aNode);
    if (aMap != null && !aMap.isEmpty ())
    {
      if (aTarget.m_aUserData == null)
        aTarget.m_aUserData = new IdentityHashMap <> ();
      aTarget.m_aUserData.put (aNode, aMap);
    }
  }

  /**
   * Returns the shared name object for a namespace aware or unaware name, creating it on first use.
   *
   * @param sNamespaceURI
   *        Namespace URI, <code>null</code> for none
   * @param sQName
   *        The qualified name. May not be <code>null</code>.
   * @param sPrefix
   *        The prefix, <code>null</code> for none
   * @param sLocalName
   *        The local name; <code>null</code> for a namespace unaware name
   * @return The name. Never <code>null</code>.
   */
  @NonNull
  public final FastName getOrCreateName (@Nullable final String sNamespaceURI,
                                         @NonNull final String sQName,
                                         @Nullable final String sPrefix,
                                         @Nullable final String sLocalName)
  {
    final boolean bNS = sLocalName != null;
    final Object aEntry = m_aNames.get (sQName);
    if (aEntry instanceof final FastName aName)
    {
      if (aName.isSame (bNS, sNamespaceURI))
        return aName;
    }
    else
      if (aEntry != null)
        for (final FastName aName : (FastName []) aEntry)
          if (aName.isSame (bNS, sNamespaceURI))
            return aName;
    final FastName ret = bNS ? FastName.createNS (sNamespaceURI, sQName, sPrefix, sLocalName)
                             : FastName.createUnaware (sQName);
    if (aEntry == null)
      m_aNames.put (sQName, ret);
    else
      if (aEntry instanceof final FastName aName)
        m_aNames.put (sQName, new FastName [] { aName, ret });
      else
      {
        final FastName [] aOld = (FastName []) aEntry;
        final FastName [] aNew = new FastName [aOld.length + 1];
        System.arraycopy (aOld, 0, aNew, 0, aOld.length);
        aNew[aOld.length] = ret;
        m_aNames.put (sQName, aNew);
      }
    return ret;
  }

  /**
   * @param sQName
   *        The node name
   * @return The shared namespace unaware name. Never <code>null</code>.
   */
  @NonNull
  public final FastName getOrCreateName (@NonNull final String sQName)
  {
    return getOrCreateName (null, sQName, null, null);
  }

  /**
   * Creates a namespace aware name after checking it as createElementNS / createAttributeNS do.
   *
   * @param sNamespaceURI
   *        Namespace URI. May be <code>null</code>.
   * @param sQName
   *        Qualified name
   * @return The name. Never <code>null</code>.
   */
  @NonNull
  final FastName getCheckedNSName (@Nullable final String sNamespaceURI, @Nullable final String sQName)
  {
    final String sNS = FastDomHelper.emptyToNull (sNamespaceURI);
    if (sQName == null)
      throw FastDomHelper.namespace ("The qualified name must not be null");
    if (m_bStrictErrorChecking && !XmlChars.isName (sQName, EXmlNameRules.FIFTH_EDITION))
      throw FastDomHelper.invalidCharacter (sQName);
    final int nColon = sQName.indexOf (':');
    final String sPrefix = nColon < 0 ? null : sQName.substring (0, nColon);
    final String sLocalName = nColon < 0 ? sQName : sQName.substring (nColon + 1);
    if (m_bStrictErrorChecking && !XmlChars.isQName (sQName, EXmlNameRules.FIFTH_EDITION))
      throw FastDomHelper.namespace ("The qualified name '" + sQName + "' is malformed");
    if (sPrefix != null && sNS == null)
      throw FastDomHelper.namespace ("A prefixed name requires a namespace URI");
    if ("xml".equals (sPrefix) && !FastDomHelper.XML_NS_URI.equals (sNS))
      throw FastDomHelper.namespace ("The prefix 'xml' is bound to '" + FastDomHelper.XML_NS_URI + "'");
    // xmlns and xmlns:* are exactly the names in the xmlns namespace (Namespaces in XML)
    final boolean bXmlns = "xmlns".equals (sQName) || "xmlns".equals (sPrefix);
    if (bXmlns != FastDomHelper.XMLNS_NS_URI.equals (sNS))
      throw FastDomHelper.namespace ("'xmlns' and the namespace '" + FastDomHelper.XMLNS_NS_URI + "' belong together");
    return getOrCreateName (sNS, sQName, sPrefix, sLocalName);
  }

  final void checkName (@Nullable final String sName)
  {
    if (m_bStrictErrorChecking && !XmlChars.isName (sName, EXmlNameRules.FIFTH_EDITION))
      throw FastDomHelper.invalidCharacter (sName);
  }

  /**
   * Internal: sets the attribute defaults of the DTD.
   *
   * @param aMap
   *        Map from element name to its default attributes. May be <code>null</code>.
   */
  public final void internalSetDefaultAttributes (@Nullable final Map <String, List <DefaultAttribute>> aMap)
  {
    m_aDefaultAttrs = aMap;
  }

  @Nullable
  final List <DefaultAttribute> getDefaultAttributes (@NonNull final String sElementName)
  {
    return m_aDefaultAttrs == null ? null : m_aDefaultAttrs.get (sElementName);
  }

  @Nullable
  final DefaultAttribute getDefaultAttribute (@NonNull final String sElementName, @NonNull final String sAttrName)
  {
    final List <DefaultAttribute> aList = getDefaultAttributes (sElementName);
    if (aList != null)
      for (final DefaultAttribute aDA : aList)
        if (aDA.getQName ().equals (sAttrName))
          return aDA;
    return null;
  }

  /**
   * Internal: creates an element without any check and without default attributes.
   *
   * @param aName
   *        The element name
   * @return The new element. Never <code>null</code>.
   */
  @NonNull
  public final FastElement internalCreateElement (@NonNull final FastName aName)
  {
    return new FastElement (this, aName);
  }

  /**
   * Internal: appends the document type.
   *
   * @param aDocType
   *        The document type created for this document
   */
  public final void internalSetDoctype (@NonNull final FastDocumentType aDocType)
  {
    internalAppendChild (aDocType);
  }

  /**
   * Internal: sets the encoding from the XML declaration, as returned by {@link #getXmlEncoding()}.
   *
   * @param s
   *        The declared encoding. May be <code>null</code>.
   */
  public final void internalSetXmlEncoding (@Nullable final String s)
  {
    m_sXmlEncoding = s;
  }

  /**
   * Internal: sets the encoding used for parsing, as returned by {@link #getInputEncoding()}.
   *
   * @param s
   *        The input encoding. May be <code>null</code>.
   */
  public final void internalSetInputEncoding (@Nullable final String s)
  {
    m_sInputEncoding = s;
  }

  /**
   * Fills a new entity reference with read-only copies of the children of the entity of the same
   * name of this document's document type (if any).
   *
   * @param aRef
   *        The entity reference
   */
  final void fillEntityReference (@NonNull final FastEntityReference aRef)
  {
    AbstractFastNode aChild;
    // A reference may have content already: adoptNode refills it from the DTD of this document
    while ((aChild = aRef.m_aFirstChild) != null)
      aRef.unlink (aChild);
    final DocumentType aDocType = getDoctype ();
    if (aDocType instanceof final FastDocumentType aFastDT)
    {
      final FastEntity aEntity = aFastDT.getEntity (aRef.getNodeName ());
      if (aEntity != null)
        for (AbstractFastNode aCur = aEntity.m_aFirstChild; aCur != null; aCur = aCur.m_aNext)
          // Copies, as a node has one parent; operation 0: the entity's user data handlers are not called
          aRef.linkBefore (FastNodeCopier.copy (aCur, this, true, (short) 0), null);
    }
    aRef.internalSetReadOnly (true);
  }

  private void _adoptOne (@NonNull final AbstractFastNode aNode, @NonNull final FastDocument aOldDoc)
  {
    if (aNode instanceof final AbstractFastParentNode aParent)
      aParent.m_aDoc = this;
    aOldDoc.moveUserData (aNode, this);
    callUserDataHandlers (aNode, null, UserDataHandler.NODE_ADOPTED);
    if (aNode instanceof final FastElement aElement)
    {
      // Defaulted attributes belong to the DTD of the old document: they are replaced by the
      // defaults of this document after the loop
      aElement.removeUnspecifiedAttributes ();
      final int nCount = aElement.getAttrCount ();
      for (int i = 0; i < nCount; i++)
      {
        final FastAttr aAttr = aElement.m_aAttrs[i];
        aAttr.m_aDoc = this;
        aOldDoc.moveUserData (aAttr, this);
        callUserDataHandlers (aAttr, null, UserDataHandler.NODE_ADOPTED);
        // The text children of attributes are not reached by the walk in adoptNode
        for (AbstractFastNode aChild = aAttr.m_aFirstChild; aChild != null; aChild = getNextInPreorder (aChild, aAttr))
        {
          if (aChild instanceof final AbstractFastParentNode aParentChild)
            aParentChild.m_aDoc = this;
          aOldDoc.moveUserData (aChild, this);
        }
      }
      aElement.applyDefaultAttributes ();
    }
  }

  @Nullable
  private static String _getXmlBase (@NonNull final FastElement aElement)
  {
    final int nCount = aElement.getAttrCount ();
    for (int i = 0; i < nCount; i++)
    {
      final FastName aName = aElement.m_aAttrs[i].m_aName;
      if (aName.getQName ().equals ("xml:base"))
        return aElement.m_aAttrs[i].getValue ();
    }
    return null;
  }

  private void _declareNamespace (@NonNull final FastElement aElement,
                                  @Nullable final String sPrefix,
                                  @NonNull final String sNamespaceURI)
  {
    final FastName aName = sPrefix == null ? getOrCreateName (FastDomHelper.XMLNS_NS_URI, "xmlns", null, "xmlns")
                                           : getOrCreateName (FastDomHelper.XMLNS_NS_URI,
                                                              "xmlns:" + sPrefix,
                                                              "xmlns",
                                                              sPrefix);
    final FastAttr aExisting = (FastAttr) aElement.getAttributeNodeNS (FastDomHelper.XMLNS_NS_URI, aName.getLocalName ());
    if (aExisting != null)
      aExisting.setValue (sNamespaceURI);
    else
      aElement.internalAddAttribute (aName, sNamespaceURI, true, false);
  }

  /**
   * @return The namespace URI declared for the prefix by a namespace declaration attribute on the
   *         element or its ancestors, <code>null</code> if none (or an undeclaration).
   */
  @Nullable
  private static String _lookupDeclaredNamespace (@NonNull final FastElement aElement, @Nullable final String sPrefix)
  {
    for (AbstractFastNode aCur = aElement; aCur != null; aCur = aCur.getFastParent ())
      if (aCur instanceof final FastElement aCurElement)
      {
        final int nCount = aCurElement.getAttrCount ();
        for (int i = 0; i < nCount; i++)
        {
          final FastAttr aAttr = aCurElement.m_aAttrs[i];
          final FastName aName = aAttr.m_aName;
          if (FastDomHelper.XMLNS_NS_URI.equals (aName.getNamespaceURI ()))
          {
            final boolean bMatch = sPrefix == null ? aName.getPrefix () == null &&
                                                     "xmlns".equals (aName.getLocalName ())
                                                   : "xmlns".equals (aName.getPrefix ()) &&
                                                     sPrefix.equals (aName.getLocalName ());
            if (bMatch)
              return FastDomHelper.emptyToNull (aAttr.getValue ());
          }
        }
      }
    return null;
  }

  private void _fixupNamespaces (@NonNull final FastElement aElement)
  {
    final FastName aName = aElement.m_aName;
    if (!aName.isNamespaceAware ())
      return;
    final String sNS = aName.getNamespaceURI ();
    final String sPrefix = aName.getPrefix ();
    // Simplified DOM Level 3 namespace fix-up: the prefix of a name is kept, a missing or different
    // declaration of it is added on the element itself
    if (sNS != null)
    {
      if (!sNS.equals (_lookupDeclaredNamespace (aElement, sPrefix)))
        _declareNamespace (aElement, sPrefix, sNS);
    }
    else
      // An element without namespace inside the scope of a default namespace needs xmlns=""
      if (sPrefix == null && _lookupDeclaredNamespace (aElement, null) != null)
        _declareNamespace (aElement, null, "");
    final int nCount = aElement.getAttrCount ();
    for (int i = 0; i < nCount; i++)
    {
      final FastName aAttrName = aElement.m_aAttrs[i].m_aName;
      final String sAttrNS = aAttrName.getNamespaceURI ();
      final String sAttrPrefix = aAttrName.getPrefix ();
      // Only prefixed attributes get a declaration; the xml prefix is predeclared
      if (sAttrNS != null &&
          sAttrPrefix != null &&
          !FastDomHelper.XMLNS_NS_URI.equals (sAttrNS) &&
          !"xml".equals (sAttrPrefix) &&
          !sAttrNS.equals (_lookupDeclaredNamespace (aElement, sAttrPrefix)))
        _declareNamespace (aElement, sAttrPrefix, sAttrNS);
    }
  }

  /**
   * @return The base URI of an element with xml:base processing.
   */
  @Nullable
  final String getElementBaseURI (@NonNull final FastElement aElement)
  {
    // collect the xml:base values up to an absolute one or the document
    final ArrayList <String> aBases = new ArrayList <> ();
    String sBase = null;
    AbstractFastNode aCur = aElement;
    while (aCur != null)
    {
      if (aCur instanceof final FastElement aCurElement)
      {
        final String sXmlBase = _getXmlBase (aCurElement);
        if (sXmlBase != null)
        {
          if (DomUriHelper.isAbsolute (sXmlBase))
          {
            sBase = sXmlBase;
            break;
          }
          aBases.add (sXmlBase);
        }
      }
      else
        if (aCur == this)
        {
          sBase = m_sDocumentURI;
          break;
        }
      aCur = aCur.getFastParent ();
    }
    // Resolve from the outermost relative xml:base inwards
    for (int i = aBases.size () - 1; i >= 0; i--)
      sBase = DomUriHelper.resolve (sBase, aBases.get (i));
    return sBase;
  }

  public String getNodeName ()
  {
    return "#document";
  }

  public short getNodeType ()
  {
    return Node.DOCUMENT_NODE;
  }

  @Override
  public Document getOwnerDocument ()
  {
    return null;
  }

  @Override
  public String getTextContent ()
  {
    return null;
  }

  @Override
  public void setTextContent (final String sTextContent)
  {
    // no effect on documents
  }

  @Override
  public String getBaseURI ()
  {
    return m_sDocumentURI;
  }

  @Override
  public Node cloneNode (final boolean bDeep)
  {
    final FastDocument ret = new FastDocument ();
    ret.m_sXmlVersion = m_sXmlVersion;
    ret.m_bXmlStandalone = m_bXmlStandalone;
    ret.m_sXmlEncoding = m_sXmlEncoding;
    ret.m_sInputEncoding = m_sInputEncoding;
    ret.m_sDocumentURI = m_sDocumentURI;
    ret.m_bStrictErrorChecking = m_bStrictErrorChecking;
    // The defaults are never modified, only replaced, so the clone can share them
    ret.m_aDefaultAttrs = m_aDefaultAttrs;
    if (bDeep)
      for (AbstractFastNode aChild = m_aFirstChild; aChild != null; aChild = aChild.m_aNext)
        ret.internalAppendChild (FastNodeCopier.copy (aChild, ret, true, UserDataHandler.NODE_CLONED));
    callUserDataHandlers (this, ret, UserDataHandler.NODE_CLONED);
    return ret;
  }

  public DocumentType getDoctype ()
  {
    for (AbstractFastNode aChild = m_aFirstChild; aChild != null; aChild = aChild.m_aNext)
      if (aChild.getNodeType () == Node.DOCUMENT_TYPE_NODE)
        return (DocumentType) aChild;
    return null;
  }

  public DOMImplementation getImplementation ()
  {
    return FastDOMImplementation.getInstance ();
  }

  public Element getDocumentElement ()
  {
    for (AbstractFastNode aChild = m_aFirstChild; aChild != null; aChild = aChild.m_aNext)
      if (aChild.getNodeType () == Node.ELEMENT_NODE)
        return (Element) aChild;
    return null;
  }

  public Element createElement (final String sTagName)
  {
    checkName (sTagName);
    final FastElement ret = new FastElement (this, getOrCreateName (sTagName));
    ret.applyDefaultAttributes ();
    return ret;
  }

  public DocumentFragment createDocumentFragment ()
  {
    return new FastDocumentFragment (this);
  }

  public Text createTextNode (final String sData)
  {
    return new FastText (this, sData == null ? "" : sData);
  }

  public Comment createComment (final String sData)
  {
    return new FastComment (this, sData == null ? "" : sData);
  }

  public CDATASection createCDATASection (final String sData)
  {
    return new FastCDATASection (this, sData == null ? "" : sData);
  }

  public ProcessingInstruction createProcessingInstruction (final String sTarget, final String sData)
  {
    checkName (sTarget);
    return new FastProcessingInstruction (this, sTarget, sData == null ? "" : sData);
  }

  public Attr createAttribute (final String sName)
  {
    checkName (sName);
    return new FastAttr (this, getOrCreateName (sName), "");
  }

  public EntityReference createEntityReference (final String sName)
  {
    checkName (sName);
    final FastEntityReference ret = new FastEntityReference (this, sName);
    fillEntityReference (ret);
    return ret;
  }

  public NodeList getElementsByTagName (final String sTagName)
  {
    return new FastElementsByTagName (this, sTagName);
  }

  public Node importNode (final Node aImportedNode, final boolean bDeep)
  {
    if (aImportedNode == null)
      throw FastDomHelper.notSupported ("Cannot import null");
    final short nType = aImportedNode.getNodeType ();
    if (nType == Node.DOCUMENT_NODE || nType == Node.DOCUMENT_TYPE_NODE)
      throw FastDomHelper.notSupported ("Nodes of type " + nType + " cannot be imported");
    return FastNodeCopier.copy (aImportedNode, this, bDeep, UserDataHandler.NODE_IMPORTED);
  }

  public Element createElementNS (final String sNamespaceURI, final String sQualifiedName)
  {
    final FastElement ret = new FastElement (this, getCheckedNSName (sNamespaceURI, sQualifiedName));
    ret.applyDefaultAttributes ();
    return ret;
  }

  public Attr createAttributeNS (final String sNamespaceURI, final String sQualifiedName)
  {
    return new FastAttr (this, getCheckedNSName (sNamespaceURI, sQualifiedName), "");
  }

  public NodeList getElementsByTagNameNS (final String sNamespaceURI, final String sLocalName)
  {
    return new FastElementsByTagName (this, sNamespaceURI, sLocalName);
  }

  public Element getElementById (final String sElementId)
  {
    if (sElementId == null)
      return null;
    // Rebuilt in one walk after any modification, as attribute values and ID flags may change
    if (m_aIDMap == null || m_nIDMapModCount != m_nModCount)
    {
      final HashMap <String, FastElement> aMap = new HashMap <> ();
      for (AbstractFastNode aCur = m_aFirstChild; aCur != null; aCur = getNextInPreorder (aCur, this))
        if (aCur instanceof final FastElement aElement)
        {
          final int nCount = aElement.getAttrCount ();
          for (int i = 0; i < nCount; i++)
          {
            final FastAttr aAttr = aElement.m_aAttrs[i];
            if (aAttr.hasFlag (F_ID))
              // With duplicate IDs the first element in document order wins
              aMap.putIfAbsent (aAttr.getValue (), aElement);
          }
        }
      m_aIDMap = aMap;
      m_nIDMapModCount = m_nModCount;
    }
    return m_aIDMap.get (sElementId);
  }

  public String getInputEncoding ()
  {
    return m_sInputEncoding;
  }

  public String getXmlEncoding ()
  {
    return m_sXmlEncoding;
  }

  public boolean getXmlStandalone ()
  {
    return m_bXmlStandalone;
  }

  public void setXmlStandalone (final boolean bXmlStandalone)
  {
    m_bXmlStandalone = bXmlStandalone;
  }

  public String getXmlVersion ()
  {
    return m_sXmlVersion;
  }

  public void setXmlVersion (final String sXmlVersion)
  {
    if (!"1.0".equals (sXmlVersion) && !"1.1".equals (sXmlVersion))
      throw FastDomHelper.notSupported ("The XML version '" + sXmlVersion + "' is not supported");
    m_sXmlVersion = sXmlVersion;
  }

  public boolean getStrictErrorChecking ()
  {
    return m_bStrictErrorChecking;
  }

  public void setStrictErrorChecking (final boolean bStrictErrorChecking)
  {
    m_bStrictErrorChecking = bStrictErrorChecking;
  }

  public String getDocumentURI ()
  {
    return m_sDocumentURI;
  }

  public void setDocumentURI (final String sDocumentURI)
  {
    m_sDocumentURI = sDocumentURI;
  }

  public Node adoptNode (final Node aSource)
  {
    if (!(aSource instanceof final AbstractFastNode aSrc))
      return null;
    switch (aSrc.getNodeType ())
    {
      case Node.DOCUMENT_NODE:
      case Node.DOCUMENT_TYPE_NODE:
      case Node.ENTITY_NODE:
      case Node.NOTATION_NODE:
        throw FastDomHelper.notSupported ("Nodes of type " + aSrc.getNodeType () + " cannot be adopted");
      default:
        break;
    }
    aSrc.checkWritable ();
    final FastDocument aOldDoc = aSrc.getOwnerFastDocument ();
    if (aSrc instanceof final FastAttr aAttr)
    {
      final FastElement aOwner = aAttr.getOwnerFastElement ();
      if (aOwner != null)
        aOwner.removeAttributeNode (aAttr);
      // An adopted attribute is always specified (DOM Level 3 Core adoptNode)
      aAttr.m_nFlags |= F_SPECIFIED;
    }
    else
    {
      final AbstractFastParentNode aParent = aSrc.getFastParent ();
      if (aParent != null)
        aParent.removeChild (aSrc);
    }
    // Same document: removing it from its parent was all there is to do
    if (aOldDoc == this)
      return aSrc;
    aSrc.m_aOwner = this;
    AbstractFastNode aCur = aSrc;
    while (aCur != null)
    {
      _adoptOne (aCur, aOldDoc);
      // The content of an entity reference is replaced from this document's DTD, not walked
      if (aCur instanceof final FastEntityReference aRef)
      {
        final AbstractFastNode aNext = getNextInPreorderSkippingChildren (aCur, aSrc);
        fillEntityReference (aRef);
        aCur = aNext;
      }
      else
        aCur = getNextInPreorder (aCur, aSrc);
    }
    // The subtree changed documents: the ID maps and live lists of both may be affected
    aOldDoc.m_nModCount++;
    m_nModCount++;
    return aSrc;
  }

  public DOMConfiguration getDomConfig ()
  {
    if (m_aDomConfig == null)
      m_aDomConfig = new FastDOMConfiguration ();
    return m_aDomConfig;
  }

  public void normalizeDocument ()
  {
    final FastDOMConfiguration aCfg = (FastDOMConfiguration) getDomConfig ();
    final boolean bComments = aCfg.isComments ();
    final boolean bCData = aCfg.isCDataSections ();
    final boolean bECW = aCfg.isElementContentWhitespace ();
    final boolean bEntities = aCfg.isEntities ();
    final boolean bNamespaces = aCfg.isNamespaces ();
    final boolean bNSDecls = aCfg.isNamespaceDeclarations ();
    AbstractFastNode aCur = m_aFirstChild;
    while (aCur != null)
    {
      // The removals below use unlink (no counting): the document counts once at the end
      final AbstractFastParentNode aParent = aCur.getFastParent ();
      switch (aCur.getNodeType ())
      {
        case Node.COMMENT_NODE:
          if (!bComments)
          {
            final AbstractFastNode aNext = getNextInPreorderSkippingChildren (aCur, this);
            aParent.unlink (aCur);
            aCur = aNext;
            continue;
          }
          break;
        case Node.TEXT_NODE:
          if (!bECW && aCur.hasFlag (F_ELEMENT_CONTENT_WS))
          {
            final AbstractFastNode aNext = getNextInPreorderSkippingChildren (aCur, this);
            aParent.unlink (aCur);
            aCur = aNext;
            continue;
          }
          break;
        case Node.CDATA_SECTION_NODE:
          if (!bCData)
          {
            final FastText aText = new FastText (this, ((FastText) aCur).m_sData);
            // Adjacent text nodes are merged by the normalize () at the end
            aParent.linkBefore (aText, aCur);
            aParent.unlink (aCur);
            aCur = aText;
          }
          break;
        case Node.ENTITY_REFERENCE_NODE:
        {
          // The read-only content of an entity reference is never visited; without "entities" it is
          // replaced by copies, and the walk continues with the first copy
          AbstractFastNode aNext = getNextInPreorderSkippingChildren (aCur, this);
          if (!bEntities)
          {
            AbstractFastNode aFirstInserted = null;
            for (AbstractFastNode aChild = ((AbstractFastParentNode) aCur).m_aFirstChild; aChild != null; aChild = aChild.m_aNext)
            {
              final AbstractFastNode aCopy = FastNodeCopier.copy (aChild, this, true, (short) 0);
              aParent.linkBefore (aCopy, aCur);
              if (aFirstInserted == null)
                aFirstInserted = aCopy;
            }
            aParent.unlink (aCur);
            if (aFirstInserted != null)
              aNext = aFirstInserted;
          }
          aCur = aNext;
          continue;
        }
        case Node.ELEMENT_NODE:
        {
          final FastElement aElement = (FastElement) aCur;
          // Without namespace declarations there is nothing to fix up
          if (!bNSDecls)
            aElement.removeNamespaceDeclarations ();
          else
            if (bNamespaces)
              _fixupNamespaces (aElement);
          break;
        }
        default:
          break;
      }
      aCur = getNextInPreorder (aCur, this);
    }
    m_nModCount++;
    normalize ();
  }

  public Node renameNode (final Node aNode, final String sNamespaceURI, final String sQualifiedName)
  {
    if (!(aNode instanceof final AbstractFastNode aFastNode) || aFastNode.getOwnerFastDocument () != this)
      throw FastDomHelper.wrongDocument ();
    final short nType = aFastNode.getNodeType ();
    if (nType != Node.ELEMENT_NODE && nType != Node.ATTRIBUTE_NODE)
      throw FastDomHelper.notSupported ("Only elements and attributes can be renamed");
    aFastNode.checkWritable ();
    final FastName aNewName = getCheckedNSName (sNamespaceURI, sQualifiedName);
    if (aFastNode instanceof final FastElement aElement)
      aElement.internalRename (aNewName);
    else
    {
      // An attached attribute is removed and added again under the new name (it may replace another
      // attribute of that name); a DTD default of the old name comes back
      final FastAttr aAttr = (FastAttr) aFastNode;
      final FastElement aOwner = aAttr.getOwnerFastElement ();
      if (aOwner != null)
        aOwner.removeAttributeNode (aAttr);
      aAttr.m_aName = aNewName;
      if (aOwner != null)
        aOwner.setAttributeNodeNS (aAttr);
    }
    m_nModCount++;
    callUserDataHandlers (aFastNode, aFastNode, UserDataHandler.NODE_RENAMED);
    return aFastNode;
  }
}
