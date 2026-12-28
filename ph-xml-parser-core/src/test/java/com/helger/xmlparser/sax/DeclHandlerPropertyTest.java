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

import static org.junit.Assert.assertEquals;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;
import org.xml.sax.ext.DefaultHandler2;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.base.string.StringReplace;
import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.dtd.DtdContentAutomatonPropertyTest;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Property based round trip test of the DTD declaration events (SAX2 <code>DeclHandler</code> and
 * <code>DTDHandler</code>). Random DTDs with element declarations (all kinds of content models,
 * written with random white space), attribute-list declarations with all attribute types and
 * default kinds, internal, external and unparsed general entities, parameter entities and notations
 * (with repeated entity and attribute definitions) are parsed in both flavours, with small buffers,
 * validating or not. The reference is computed by the test from the declarations and the Javadoc of
 * <code>DeclHandler</code>/<code>DTDHandler</code>: only the first declaration of an entity or an
 * attribute is reported; content models and enumerated types with all white space removed (and no
 * other normalisation, which the Javadoc leaves to the parser; the JDK does none either);
 * attribute default values normalised (XML 1.0 section 3.3.3); entity values as replacement text
 * (character and parameter entity references expanded, general entity references bypassed, section
 * 4.5); system identifiers resolved when resolve-dtd-uris is on. The DTD is given in three forms
 * with the same expected declaration events: written directly into the internal subset; each
 * declaration as the replacement text of a parameter entity referenced between declarations; and
 * in the external subset with parameter entity references inside the declarations (plus the events
 * of these parameter entity declarations).
 *
 * @author Philip Helger
 */
public final class DeclHandlerPropertyTest
{
  private static final String [] ELEMENT_NAMES = { "r", "e1", "e2", "e3" };
  private static final String [] GENERAL_ENTITIES = { "g1", "g2", "g3" };
  private static final String [] PARAMETER_ENTITIES = { "p1", "p2" };
  private static final String [] NOTATIONS = { "n1", "n2", "n3" };
  private static final String [] ATTR_NAMES = { "x", "y", "z" };
  private static final String [] ATTR_TYPES = { "CDATA", "ID", "IDREF", "IDREFS", "ENTITY", "ENTITIES", "NMTOKEN", "NMTOKENS" };
  private static final String [] WHITE_SPACE = { " ", "\n", "\t", "  " };
  private static final String [] SYSTEM_IDS = { "http://example.org/a.ent", "http://example.org/dir/b.dtd" };
  private static final String RELATIVE_SYSTEM_ID = "rel/c.ent";
  private static final String [] PUBLIC_IDS = { "-//Test//Pub A//EN", "pubB" };
  private static final String EXTERNAL_SUBSET_URI = "http://example.org/ext.dtd";
  /** Pieces of entity values as written and their replacement text (XML 1.0 section 4.5) */
  private static final String [] [] ENTITY_VALUE_PIECES = { { "v", "v" },
                                                            { " ", " " },
                                                            { "\n", "\n" },
                                                            { "\t", "\t" },
                                                            { "&#65;", "A" },
                                                            { "&#x42;", "B" },
                                                            { "&#37;", "%" },
                                                            { "&#60;", "<" },
                                                            { "&#38;#38;", "&#38;" },
                                                            { "&amp;", "&amp;" },
                                                            { "&lt;", "&lt;" },
                                                            { "'", "'" } };
  /** Pieces of default values as written */
  private static final String [] ATTR_VALUE_PIECES = { "v", "w", " ", "\t", "\n", "&#9;", "&#32;", "&amp;", "&lt;", "&#x41;", "'" };
  /** Replacement texts of the parameter entities referenced in entity values */
  private static final String [] PE_IN_VALUE_TEXTS = { "pe", "pe text" };

  /** The forms in which the DTD is given */
  private enum EVariant
  {
    /** The declarations in the internal subset */
    DIRECT,
    /** Each declaration in the internal subset as replacement text of a parameter entity */
    PE_WRAPPED,
    /** The external subset, parameter entity references within declarations */
    EXTERNAL_WITH_PE_REFS
  }

  /** A parameter entity reference to insert into a declaration of the external subset form */
  private record PEInsertion (int position, @NonNull String replacementText)
  {}

  /** One declaration in its written forms with the events it causes */
  private static final class Decl
  {
    /** The text in the internal subset and for wrapping in a parameter entity */
    private final String m_sText;
    /** The text in the external subset (with parameter entity references) */
    private final StringBuilder m_aExtText = new StringBuilder ();
    /** Events of the parameter entities declared for the external subset form */
    private final List <String> m_aExtPEEvents = new ArrayList <> ();
    /** Pairs of the key for "first declaration wins" (or null) and the event */
    private final List <String []> m_aEvents = new ArrayList <> ();

    Decl (@NonNull final String sText)
    {
      m_sText = sText;
    }

    @NonNull
    Decl addEvent (@Nullable final String sKey, @NonNull final String sEvent)
    {
      m_aEvents.add (new String [] { sKey, sEvent });
      return this;
    }
  }

  /** The state while drawing one sample */
  private static final class Context
  {
    private final EVariant m_eVariant;
    private final boolean m_bResolveDtdURIs;
    private final Set <String> m_aUsedNames = new HashSet <> ();
    private final AtomicInteger m_aPECounter = new AtomicInteger ();

    Context (@NonNull final EVariant eVariant, final boolean bResolveDtdURIs)
    {
      m_eVariant = eVariant;
      m_bResolveDtdURIs = bResolveDtdURIs;
    }

    /**
     * Declares a parameter entity for the external subset form.
     *
     * @return The reference to it
     */
    @NonNull
    String declarePE (@NonNull final Decl aDecl, @NonNull final String sReplacementText)
    {
      final String sName = "q" + m_aPECounter.getAndIncrement ();
      aDecl.m_aExtText.append ("<!ENTITY % ").append (sName).append (" \"").append (sReplacementText).append ("\">\n");
      aDecl.m_aExtPEEvents.add (_internalEntityEvent ("%" + sName, sReplacementText));
      return "%" + sName + ";";
    }
  }

  /** A random DTD with the parser settings */
  private static final class Sample
  {
    private final List <Decl> m_aDecls = new ArrayList <> ();
    private EVariant m_eVariant;
    private boolean m_bResolveDtdURIs;
    private boolean m_bValidating;
    private EParserFlavour m_eFlavour;
    private int m_nBufferSize;

    @NonNull
    String getExternalSubset ()
    {
      final StringBuilder aSB = new StringBuilder ();
      for (final Decl aDecl : m_aDecls)
        aSB.append (aDecl.m_aExtText).append ('\n');
      return aSB.toString ();
    }

    @NonNull
    String getDocument ()
    {
      if (m_eVariant == EVariant.EXTERNAL_WITH_PE_REFS)
        return "<!DOCTYPE r SYSTEM \"" + EXTERNAL_SUBSET_URI + "\">\n<r/>";
      final StringBuilder aSB = new StringBuilder ("<!DOCTYPE r [\n");
      for (int i = 0; i < m_aDecls.size (); i++)
      {
        final String sText = m_aDecls.get (i).m_sText;
        if (m_eVariant == EVariant.DIRECT)
          aSB.append (sText);
        else
          aSB.append ("<!ENTITY % w").append (i).append (" '").append (_escapeForEntityValue (sText)).append ("'>%w").append (i).append (';');
        aSB.append ('\n');
      }
      return aSB.append ("]>\n<r/>").toString ();
    }

    @Override
    public String toString ()
    {
      return getDocument () +
             (m_eVariant == EVariant.EXTERNAL_WITH_PE_REFS ? "\nexternal subset:\n" + getExternalSubset () : "\n") +
             "resolve-dtd-uris=" +
             m_bResolveDtdURIs +
             " validating=" +
             m_bValidating +
             " " +
             m_eFlavour +
             " buffer=" +
             m_nBufferSize;
    }
  }

  /** Records the declaration events */
  private static final class DeclEventRecorder extends DefaultHandler2
  {
    private final List <String> m_aEvents = new ArrayList <> ();

    @Override
    public void elementDecl (final String sName, final String sModel)
    {
      m_aEvents.add (_elementEvent (sName, sModel));
    }

    @Override
    public void attributeDecl (final String sEName, final String sAName, final String sType, final String sMode, final String sValue)
    {
      m_aEvents.add (_attributeEvent (sEName, sAName, sType, sMode, sValue));
    }

    @Override
    public void internalEntityDecl (final String sName, final String sValue)
    {
      m_aEvents.add (_internalEntityEvent (sName, sValue));
    }

    @Override
    public void externalEntityDecl (final String sName, final String sPublicID, final String sSystemID)
    {
      m_aEvents.add (_externalEntityEvent (sName, sPublicID, sSystemID));
    }

    @Override
    public void unparsedEntityDecl (final String sName, final String sPublicID, final String sSystemID, final String sNotation)
    {
      m_aEvents.add (_unparsedEntityEvent (sName, sPublicID, sSystemID, sNotation));
    }

    @Override
    public void notationDecl (final String sName, final String sPublicID, final String sSystemID)
    {
      m_aEvents.add (_notationEvent (sName, sPublicID, sSystemID));
    }

    @Override
    public void fatalError (final SAXParseException ex) throws SAXParseException
    {
      throw ex;
    }
  }

  /** Random DTDs with random settings */
  private static final IGenerator <Sample> SAMPLES = aChoices -> {
    final Sample ret = new Sample ();
    ret.m_eVariant = EVariant.values ()[_draw (aChoices, EVariant.values ().length - 1)];
    ret.m_bResolveDtdURIs = _draw (aChoices, 1) == 0;
    ret.m_bValidating = _draw (aChoices, 1) == 1;
    ret.m_eFlavour = _draw (aChoices, 1) == 0 ? EParserFlavour.FAST : EParserFlavour.COMPACT;
    ret.m_nBufferSize = _draw (aChoices, 1) == 0 ? -1 : 1 + _draw (aChoices, 15);
    final Context aCtx = new Context (ret.m_eVariant, ret.m_bResolveDtdURIs);
    final int nDecls = 1 + _draw (aChoices, 9);
    for (int i = 0; i < nDecls; i++)
    {
      final Decl aDecl = _drawDecl (aChoices, aCtx);
      if (aDecl != null)
        ret.m_aDecls.add (aDecl);
    }
    return ret;
  };

  @NonNull
  private static String _elementEvent (@NonNull final String sName, @NonNull final String sModel)
  {
    return "elementDecl " + sName + " " + sModel;
  }

  @NonNull
  private static String _attributeEvent (@NonNull final String sEName,
                                         @NonNull final String sAName,
                                         @NonNull final String sType,
                                         @Nullable final String sMode,
                                         @Nullable final String sValue)
  {
    return "attributeDecl " + sEName + " " + sAName + " " + sType + " " + sMode + " " + (sValue == null ? "null" : "[" + sValue + "]");
  }

  @NonNull
  private static String _internalEntityEvent (@NonNull final String sName, @NonNull final String sValue)
  {
    return "internalEntityDecl " + sName + " [" + sValue + "]";
  }

  @NonNull
  private static String _externalEntityEvent (@NonNull final String sName,
                                               @Nullable final String sPublicID,
                                               @Nullable final String sSystemID)
  {
    return "externalEntityDecl " + sName + " " + sPublicID + " " + sSystemID;
  }

  @NonNull
  private static String _unparsedEntityEvent (@NonNull final String sName,
                                              @Nullable final String sPublicID,
                                              @Nullable final String sSystemID,
                                              @NonNull final String sNotation)
  {
    return "unparsedEntityDecl " + sName + " " + sPublicID + " " + sSystemID + " " + sNotation;
  }

  @NonNull
  private static String _notationEvent (@NonNull final String sName, @Nullable final String sPublicID, @Nullable final String sSystemID)
  {
    return "notationDecl " + sName + " " + sPublicID + " " + sSystemID;
  }

  /**
   * @return The text as entity value literal in single quotes, whose replacement text is the text
   *         itself
   */
  @NonNull
  private static String _escapeForEntityValue (@NonNull final String sText)
  {
    return sText.replace ("&", "&#38;").replace ("%", "&#37;").replace ("'", "&#39;");
  }

  private static int _draw (@NonNull final ChoiceSequence aChoices, final int nMax)
  {
    return (int) aChoices.draw (nMax);
  }

  @NonNull
  private static String _drawWS (@NonNull final ChoiceSequence aChoices)
  {
    return WHITE_SPACE[_draw (aChoices, WHITE_SPACE.length - 1)];
  }

  @NonNull
  private static String _drawOptionalWS (@NonNull final ChoiceSequence aChoices)
  {
    return _draw (aChoices, 1) == 0 ? "" : _drawWS (aChoices);
  }

  /**
   * @return The model or enumeration with random white space where productions [47] to [51], [58]
   *         and [59] allow it (not before an occurrence indicator)
   */
  @NonNull
  private static String _spaceOut (@NonNull final ChoiceSequence aChoices, @NonNull final String sCompact)
  {
    final StringBuilder aSB = new StringBuilder ();
    for (final char c : sCompact.toCharArray ())
    {
      if (c == '|' || c == ',' || c == ')')
        aSB.append (_drawOptionalWS (aChoices));
      aSB.append (c);
      if (c == '(' || c == '|' || c == ',')
        aSB.append (_drawOptionalWS (aChoices));
    }
    return aSB.toString ();
  }

  /**
   * @return A group of distinct names from the list, e.g. <code>(a|b)</code>
   */
  @NonNull
  private static String _drawNameGroup (@NonNull final ChoiceSequence aChoices,
                                        @NonNull final String sPrefix,
                                        @NonNull final String [] aNames,
                                        @NonNull final String sSuffix)
  {
    final List <String> aGroup = new ArrayList <> ();
    final int nCount = 1 + _draw (aChoices, aNames.length - 1);
    for (int i = 0; i < nCount; i++)
    {
      final String sName = aNames[_draw (aChoices, aNames.length - 1)];
      if (!aGroup.contains (sName))
        aGroup.add (sName);
    }
    return sPrefix + String.join ("|", aGroup) + sSuffix;
  }

  @NonNull
  private static String _drawContentModel (@NonNull final ChoiceSequence aChoices)
  {
    return switch (_draw (aChoices, 5))
    {
      case 0 -> "EMPTY";
      case 1 -> "ANY";
      case 2 -> "(#PCDATA)";
      case 3 -> "(#PCDATA)*";
      case 4 -> _drawNameGroup (aChoices, "(#PCDATA|", new String [] { "a", "b", "c" }, ")*");
      default -> DtdContentAutomatonPropertyTest.MODELS.generate (aChoices);
    };
  }

  @Nullable
  private static Decl _drawElementDecl (@NonNull final ChoiceSequence aChoices, @NonNull final Context aCtx)
  {
    final String sName = ELEMENT_NAMES[_draw (aChoices, ELEMENT_NAMES.length - 1)];
    final String sModel = _drawContentModel (aChoices);
    final String sWritten = _spaceOut (aChoices, sModel);
    final boolean bPE = _draw (aChoices, 1) == 1;
    // VC Unique Element Type Declaration: the events of a repeated declaration are not specified
    if (!aCtx.m_aUsedNames.add ("element " + sName))
      return null;
    final String sPrefix = "<!ELEMENT" + _drawWS (aChoices) + sName + _drawWS (aChoices);
    final String sSuffix = _drawOptionalWS (aChoices) + ">";
    final Decl ret = new Decl (sPrefix + sWritten + sSuffix);
    final String sExtModel = bPE ? aCtx.declarePE (ret, sWritten) : sWritten;
    ret.m_aExtText.append (sPrefix).append (sExtModel).append (sSuffix);
    // DeclHandler.elementDecl: parameter entities resolved, all white space removed
    return ret.addEvent (null, _elementEvent (sName, sModel));
  }

  /**
   * Attribute-value normalisation of XML 1.0 section 3.3.3 for the pieces of
   * {@link #ATTR_VALUE_PIECES}.
   */
  @NonNull
  private static String _normaliseAttrValue (@NonNull final String sRaw, final boolean bTokenized)
  {
    String ret = StringReplace.replaceAll (StringReplace.replaceAll (sRaw, '\t', ' '), '\n', ' ')
                     .replace ("&#9;", "\t")
                     .replace ("&#32;", " ")
                     .replace ("&amp;", "&")
                     .replace ("&lt;", "<")
                     .replace ("&#x41;", "A");
    if (bTokenized)
    {
      // only spaces (#x20) are collapsed, a tab from a character reference stays
      int nStart = 0;
      int nEnd = ret.length ();
      while (nStart < nEnd && ret.charAt (nStart) == ' ')
        nStart++;
      while (nEnd > nStart && ret.charAt (nEnd - 1) == ' ')
        nEnd--;
      ret = ret.substring (nStart, nEnd);
      while (ret.contains ("  "))
        ret = ret.replace ("  ", " ");
    }
    return ret;
  }

  @NonNull
  private static Decl _drawAttlistDecl (@NonNull final ChoiceSequence aChoices, @NonNull final Context aCtx)
  {
    final String sElement = ELEMENT_NAMES[_draw (aChoices, 2)];
    final StringBuilder aText = new StringBuilder ("<!ATTLIST").append (_drawWS (aChoices)).append (sElement);
    final StringBuilder aExtText = new StringBuilder (aText);
    final List <String []> aEvents = new ArrayList <> ();
    final List <PEInsertion> aExtPEs = new ArrayList <> ();
    final int nDefs = 1 + _draw (aChoices, 2);
    for (int i = 0; i < nDefs; i++)
    {
      final String sName = ATTR_NAMES[_draw (aChoices, ATTR_NAMES.length - 1)];
      final int nType = _draw (aChoices, ATTR_TYPES.length + 1);
      final String sType;
      final String sWrittenType;
      if (nType < ATTR_TYPES.length)
      {
        sType = ATTR_TYPES[nType];
        sWrittenType = sType;
      }
      else
        if (nType == ATTR_TYPES.length)
        {
          sType = _drawNameGroup (aChoices, "(", new String [] { "t1", "t2", "t3" }, ")");
          sWrittenType = _spaceOut (aChoices, sType);
        }
        else
        {
          final String sGroup = _drawNameGroup (aChoices, "(", NOTATIONS, ")");
          sType = "NOTATION " + sGroup;
          sWrittenType = "NOTATION" + _drawWS (aChoices) + _spaceOut (aChoices, sGroup);
        }
      final int nMode = _draw (aChoices, 3);
      final String sMode = switch (nMode)
      {
        case 0 -> "#IMPLIED";
        case 1 -> "#REQUIRED";
        case 2 -> "#FIXED";
        default -> null;
      };
      String sRawDefault = null;
      if (nMode >= 2)
      {
        final StringBuilder aSB = new StringBuilder ();
        final int nPieces = _draw (aChoices, 4);
        for (int j = 0; j < nPieces; j++)
          aSB.append (ATTR_VALUE_PIECES[_draw (aChoices, ATTR_VALUE_PIECES.length - 1)]);
        sRawDefault = aSB.toString ();
      }
      final boolean bPE = _draw (aChoices, 1) == 1;
      final String sWS1 = _drawWS (aChoices);
      final String sWS2 = _drawWS (aChoices);
      final String sWS3 = _drawWS (aChoices);
      final String sDefaultDecl = (sMode == null ? "" : sMode) +
                                  (sRawDefault == null ? "" : (sMode == null ? "" : _drawWS (aChoices)) + "\"" + sRawDefault + "\"");
      aText.append (sWS1).append (sName).append (sWS2).append (sWrittenType).append (sWS3).append (sDefaultDecl);
      aExtText.append (sWS1).append (sName).append (sWS2);
      if (bPE)
        aExtPEs.add (new PEInsertion (aExtText.length (), sWrittenType));
      else
        aExtText.append (sWrittenType);
      aExtText.append (sWS3).append (sDefaultDecl);
      // DeclHandler.attributeDecl: only the first definition of an attribute
      aEvents.add (new String [] { "attribute " + sElement + " " + sName,
                                   _attributeEvent (sElement,
                                                    sName,
                                                    sType,
                                                    sMode,
                                                    sRawDefault == null ? null
                                                                        : _normaliseAttrValue (sRawDefault,
                                                                                               !sType.equals ("CDATA"))) });
    }
    final String sSuffix = _drawOptionalWS (aChoices) + ">";
    final Decl ret = new Decl (aText.append (sSuffix).toString ());
    // the parameter entities for the types are declared before the declaration; the references are
    // inserted from the end, so that the recorded positions stay valid
    final List <String> aRefs = new ArrayList <> ();
    for (final PEInsertion aPE : aExtPEs)
      aRefs.add (aCtx.declarePE (ret, aPE.replacementText ()));
    for (int i = aExtPEs.size () - 1; i >= 0; i--)
      aExtText.insert (aExtPEs.get (i).position (), aRefs.get (i));
    ret.m_aExtText.append (aExtText).append (sSuffix);
    ret.m_aEvents.addAll (aEvents);
    return ret;
  }

  @NonNull
  private static String _drawSystemID (@NonNull final ChoiceSequence aChoices, @NonNull final Context aCtx)
  {
    // a relative system identifier only where its resolution does not depend on the current
    // directory
    final boolean bRelativeAllowed = !aCtx.m_bResolveDtdURIs || aCtx.m_eVariant == EVariant.EXTERNAL_WITH_PE_REFS;
    final int n = _draw (aChoices, bRelativeAllowed ? SYSTEM_IDS.length : SYSTEM_IDS.length - 1);
    return n < SYSTEM_IDS.length ? SYSTEM_IDS[n] : RELATIVE_SYSTEM_ID;
  }

  /**
   * @return The system identifier as DTDHandler/DeclHandler report it: resolved against the base URI
   *         (the external subset) with resolve-dtd-uris
   */
  @Nullable
  private static String _reportedSystemID (@Nullable final String sSystemID, @NonNull final Context aCtx)
  {
    if (sSystemID == null || !aCtx.m_bResolveDtdURIs || !sSystemID.equals (RELATIVE_SYSTEM_ID))
      return sSystemID;
    return "http://example.org/" + sSystemID;
  }

  @NonNull
  private static Decl _drawEntityDecl (@NonNull final ChoiceSequence aChoices, @NonNull final Context aCtx)
  {
    final boolean bParameter = _draw (aChoices, 2) == 2;
    final String sName = bParameter ? PARAMETER_ENTITIES[_draw (aChoices, PARAMETER_ENTITIES.length - 1)]
                                    : GENERAL_ENTITIES[_draw (aChoices, GENERAL_ENTITIES.length - 1)];
    final String sReportedName = bParameter ? "%" + sName : sName;
    final String sPrefix = "<!ENTITY" + _drawWS (aChoices) + (bParameter ? "%" + _drawWS (aChoices) : "") + sName + _drawWS (aChoices);
    final String sSuffix = _drawOptionalWS (aChoices) + ">";
    // XML 1.0 section 4.2 and DeclHandler: the first declaration of an entity is binding
    final String sKey = "entity " + sReportedName;
    final int nKind = _draw (aChoices, bParameter ? 1 : 2);
    if (nKind == 0)
    {
      final List <String []> aPieces = new ArrayList <> ();
      final int nPieces = _draw (aChoices, 4);
      for (int i = 0; i < nPieces; i++)
        aPieces.add (ENTITY_VALUE_PIECES[_draw (aChoices, ENTITY_VALUE_PIECES.length - 1)]);
      final StringBuilder aWritten = new StringBuilder ();
      final StringBuilder aReplacement = new StringBuilder ();
      for (final String [] aPiece : aPieces)
      {
        aWritten.append (aPiece[0]);
        aReplacement.append (aPiece[1]);
      }
      final Decl ret = new Decl (sPrefix + "\"" + aWritten + "\"" + sSuffix);
      // the external subset form may have a parameter entity reference between the pieces: its
      // replacement text is included in the literal (section 4.4.5)
      final int nPEPos = _draw (aChoices, nPieces + 1) - 1;
      if (nPEPos >= 0)
      {
        final String sPEText = PE_IN_VALUE_TEXTS[_draw (aChoices, PE_IN_VALUE_TEXTS.length - 1)];
        final String sRef = aCtx.declarePE (ret, sPEText);
        final StringBuilder aExtWritten = new StringBuilder ();
        final StringBuilder aExtReplacement = new StringBuilder ();
        for (int i = 0; i <= aPieces.size (); i++)
        {
          if (i == nPEPos)
          {
            aExtWritten.append (sRef);
            aExtReplacement.append (sPEText);
          }
          if (i < aPieces.size ())
          {
            aExtWritten.append (aPieces.get (i)[0]);
            aExtReplacement.append (aPieces.get (i)[1]);
          }
        }
        ret.m_aExtText.append (sPrefix).append ('"').append (aExtWritten).append ('"').append (sSuffix);
        if (aCtx.m_eVariant == EVariant.EXTERNAL_WITH_PE_REFS)
          return ret.addEvent (sKey, _internalEntityEvent (sReportedName, aExtReplacement.toString ()));
      }
      else
        ret.m_aExtText.append (ret.m_sText);
      return ret.addEvent (sKey, _internalEntityEvent (sReportedName, aReplacement.toString ()));
    }
    final String sPublicID = _draw (aChoices, 1) == 0 ? null : PUBLIC_IDS[_draw (aChoices, PUBLIC_IDS.length - 1)];
    final String sSystemID = _drawSystemID (aChoices, aCtx);
    final String sExternalID = (sPublicID == null ? "SYSTEM" : "PUBLIC" + _drawWS (aChoices) + "\"" + sPublicID + "\"") +
                               _drawWS (aChoices) +
                               "\"" +
                               sSystemID +
                               "\"";
    if (nKind == 1)
    {
      final Decl ret = new Decl (sPrefix + sExternalID + sSuffix);
      ret.m_aExtText.append (ret.m_sText);
      return ret.addEvent (sKey, _externalEntityEvent (sReportedName, sPublicID, _reportedSystemID (sSystemID, aCtx)));
    }
    final String sNotation = NOTATIONS[_draw (aChoices, NOTATIONS.length - 1)];
    final Decl ret = new Decl (sPrefix + sExternalID + _drawWS (aChoices) + "NDATA" + _drawWS (aChoices) + sNotation + sSuffix);
    ret.m_aExtText.append (ret.m_sText);
    return ret.addEvent (sKey, _unparsedEntityEvent (sName, sPublicID, _reportedSystemID (sSystemID, aCtx), sNotation));
  }

  @Nullable
  private static Decl _drawNotationDecl (@NonNull final ChoiceSequence aChoices, @NonNull final Context aCtx)
  {
    final String sName = NOTATIONS[_draw (aChoices, NOTATIONS.length - 1)];
    final int nKind = _draw (aChoices, 2);
    final String sPublicID = nKind == 0 ? null : PUBLIC_IDS[_draw (aChoices, PUBLIC_IDS.length - 1)];
    final String sSystemID = nKind == 1 ? null : _drawSystemID (aChoices, aCtx);
    // VC Unique Notation Name: the events of a repeated declaration are not specified
    if (!aCtx.m_aUsedNames.add ("notation " + sName))
      return null;
    final StringBuilder aSB = new StringBuilder ("<!NOTATION").append (_drawWS (aChoices)).append (sName).append (_drawWS (aChoices));
    if (sPublicID == null)
      aSB.append ("SYSTEM");
    else
      aSB.append ("PUBLIC").append (_drawWS (aChoices)).append ('"').append (sPublicID).append ('"');
    if (sSystemID != null)
      aSB.append (_drawWS (aChoices)).append ('"').append (sSystemID).append ('"');
    aSB.append (_drawOptionalWS (aChoices)).append ('>');
    final Decl ret = new Decl (aSB.toString ());
    ret.m_aExtText.append (ret.m_sText);
    return ret.addEvent (null, _notationEvent (sName, sPublicID, _reportedSystemID (sSystemID, aCtx)));
  }

  @Nullable
  private static Decl _drawDecl (@NonNull final ChoiceSequence aChoices, @NonNull final Context aCtx)
  {
    return switch (_draw (aChoices, 3))
    {
      case 0 -> _drawElementDecl (aChoices, aCtx);
      case 1 -> _drawAttlistDecl (aChoices, aCtx);
      case 2 -> _drawEntityDecl (aChoices, aCtx);
      default -> _drawNotationDecl (aChoices, aCtx);
    };
  }

  /**
   * @return The expected events in declaration order
   */
  @NonNull
  private static List <String> _expected (@NonNull final Sample aSample)
  {
    final List <String> ret = new ArrayList <> ();
    final Set <String> aSeenKeys = new HashSet <> ();
    for (int i = 0; i < aSample.m_aDecls.size (); i++)
    {
      final Decl aDecl = aSample.m_aDecls.get (i);
      if (aSample.m_eVariant == EVariant.PE_WRAPPED)
        ret.add (_internalEntityEvent ("%w" + i, aDecl.m_sText));
      else
        if (aSample.m_eVariant == EVariant.EXTERNAL_WITH_PE_REFS)
          ret.addAll (aDecl.m_aExtPEEvents);
      for (final String [] aEvent : aDecl.m_aEvents)
        if (aEvent[0] == null || aSeenKeys.add (aEvent[0]))
          ret.add (aEvent[1]);
    }
    return ret;
  }

  @NonNull
  private static List <String> _parse (@NonNull final Sample aSample) throws Exception
  {
    final PhXmlXMLReader aReader = new PhXmlXMLReader (aSample.m_eFlavour);
    aReader.setFeature ("http://xml.org/sax/features/validation", aSample.m_bValidating);
    aReader.setFeature ("http://xml.org/sax/features/resolve-dtd-uris", aSample.m_bResolveDtdURIs);
    aReader.getSettings ().setCharBufferSize (aSample.m_nBufferSize);
    final DeclEventRecorder aRecorder = new DeclEventRecorder ();
    aReader.setContentHandler (aRecorder);
    aReader.setDTDHandler (aRecorder);
    aReader.setErrorHandler (aRecorder);
    aReader.setProperty ("http://xml.org/sax/properties/declaration-handler", aRecorder);
    final String sExternalSubset = aSample.getExternalSubset ();
    aReader.setEntityResolver ( (sPublicID, sSystemID) -> {
      if (!EXTERNAL_SUBSET_URI.equals (sSystemID))
        throw new IllegalStateException ("Unexpected entity " + sSystemID);
      final InputSource ret = new InputSource (new NonBlockingStringReader (sExternalSubset));
      ret.setSystemId (sSystemID);
      return ret;
    });
    aReader.parse (new InputSource (new NonBlockingStringReader (aSample.getDocument ())));
    return aRecorder.m_aEvents;
  }

  @Test
  public void testDeclarationEventsEqualReference ()
  {
    new PropertyChecker ().setTries (1000).forAll (SAMPLES, aSample -> {
      assertEquals (aSample.toString (), _expected (aSample), _parse (aSample));
    });
  }
}
