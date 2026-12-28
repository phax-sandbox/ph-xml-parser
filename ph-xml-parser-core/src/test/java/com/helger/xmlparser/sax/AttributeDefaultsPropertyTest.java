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
import java.util.Collections;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.jspecify.annotations.NonNull;
import org.jspecify.annotations.Nullable;
import org.junit.Test;
import org.xml.sax.Attributes;
import org.xml.sax.InputSource;
import org.xml.sax.SAXParseException;
import org.xml.sax.ext.Attributes2;
import org.xml.sax.helpers.DefaultHandler;

import com.helger.base.io.nonblocking.NonBlockingStringReader;
import com.helger.base.string.StringHelper;
import com.helger.unittest.property.ChoiceSequence;
import com.helger.unittest.property.IGenerator;
import com.helger.unittest.property.PropertyChecker;
import com.helger.xmlparser.parser.EParserFlavour;

/**
 * Property based test of attribute defaults (XML 1.0 section 3.3.2). Random ATTLIST declarations
 * (split over several declarations, with repeated definitions of which the first is binding, all
 * default kinds #REQUIRED, #IMPLIED, #FIXED and literal) and random specified attributes are
 * parsed. The reference is computed by the test from the specification: the reported attribute list
 * (values after attribute-value normalisation of section 3.3.3, the type and the specified flag of
 * <code>Attributes2</code>) contains the specified attributes and the defaults of all other
 * attributes with a default value; in validating mode exactly the violations of the validity
 * constraints Required Attribute and Fixed Attribute Default are reported, in non-validating mode
 * no error at all.
 *
 * @author Philip Helger
 */
public final class AttributeDefaultsPropertyTest
{
  private static final String [] NAMES = { "x", "y", "z", "w" };
  private static final String [] TOKENS = { "t1", "t2", "t3" };
  private static final String [] PADDING = { "", " ", "\t", "\n " };
  private static final String [] CDATA_PIECES = { "v", "w", " ", "\t", "\n", "&#9;", "&#32;", "&amp;" };
  private static final String [] MODES = { "#IMPLIED", "#REQUIRED", "#FIXED", "" };
  private static final Pattern REQUIRED = Pattern.compile ("Attribute '([^']*)' is required for element type .*", Pattern.DOTALL);
  private static final Pattern FIXED = Pattern.compile ("Attribute '([^']*)' with value '.*' must have the fixed value .*",
                                                        Pattern.DOTALL);

  /** The attribute types used: the declaration and the SAX type */
  private enum EType
  {
    CDATA ("CDATA", "CDATA"),
    NMTOKEN ("NMTOKEN", "NMTOKEN"),
    NMTOKENS ("NMTOKENS", "NMTOKENS"),
    ENUMERATION ("(t1|t2|t3)", "NMTOKEN");

    private final String m_sDecl;
    private final String m_sSaxType;

    EType (@NonNull final String sDecl, @NonNull final String sSaxType)
    {
      m_sDecl = sDecl;
      m_sSaxType = sSaxType;
    }
  }

  /** One attribute definition */
  private record AttDef (@NonNull String name, @NonNull EType type, @NonNull String mode, @NonNull String rawDefault)
  {
    boolean hasDefault ()
    {
      return mode.equals ("#FIXED") || mode.isEmpty ();
    }
  }

  /** One specified attribute */
  private record Attr (@NonNull String name, @NonNull String rawValue)
  {}

  /** A random document with the parser settings */
  private static final class Sample
  {
    private final List <List <AttDef>> m_aAttlists = new ArrayList <> ();
    private final List <Attr> m_aSpecified = new ArrayList <> ();
    private boolean m_bValidating;
    private boolean m_bNamespaces;
    private EParserFlavour m_eFlavour;
    private int m_nBufferSize;

    /**
     * @return The binding definition: the first one (XML 1.0 section 3.3)
     */
    @Nullable
    AttDef getDef (@NonNull final String sName)
    {
      for (final List <AttDef> aAttlist : m_aAttlists)
        for (final AttDef aDef : aAttlist)
          if (aDef.name ().equals (sName))
            return aDef;
      return null;
    }

    @Nullable
    Attr getSpecified (@NonNull final String sName)
    {
      for (final Attr aAttr : m_aSpecified)
        if (aAttr.name ().equals (sName))
          return aAttr;
      return null;
    }

    @NonNull
    String getDocument ()
    {
      final StringBuilder aSB = new StringBuilder ("<!DOCTYPE e [\n<!ELEMENT e EMPTY>\n");
      for (final List <AttDef> aAttlist : m_aAttlists)
      {
        aSB.append ("<!ATTLIST e");
        for (final AttDef aDef : aAttlist)
        {
          aSB.append ("\n  ").append (aDef.name ()).append (' ').append (aDef.type ().m_sDecl).append (' ').append (aDef.mode ());
          if (aDef.hasDefault ())
            aSB.append (" \"").append (aDef.rawDefault ()).append ('"');
        }
        aSB.append (">\n");
      }
      aSB.append ("]>\n<e");
      for (final Attr aAttr : m_aSpecified)
        aSB.append (' ').append (aAttr.name ()).append ("=\"").append (aAttr.rawValue ()).append ('"');
      return aSB.append ("/>").toString ();
    }

    @Override
    public String toString ()
    {
      return getDocument () +
             " validating=" +
             m_bValidating +
             " namespaces=" +
             m_bNamespaces +
             " " +
             m_eFlavour +
             " buffer=" +
             m_nBufferSize;
    }
  }

  /** Random documents with random settings */
  private static final IGenerator <Sample> SAMPLES = aChoices -> {
    final Sample ret = new Sample ();
    ret.m_bValidating = _draw (aChoices, 3) != 0;
    ret.m_bNamespaces = _draw (aChoices, 1) == 1;
    ret.m_eFlavour = _draw (aChoices, 1) == 0 ? EParserFlavour.FAST : EParserFlavour.COMPACT;
    ret.m_nBufferSize = _draw (aChoices, 1) == 0 ? -1 : 1 + _draw (aChoices, 15);
    final int nAttlists = 1 + _draw (aChoices, 2);
    for (int i = 0; i < nAttlists; i++)
    {
      final List <AttDef> aAttlist = new ArrayList <> ();
      final int nDefs = 1 + _draw (aChoices, 2);
      for (int j = 0; j < nDefs; j++)
      {
        final EType eType = EType.values ()[_draw (aChoices, EType.values ().length - 1)];
        aAttlist.add (new AttDef (NAMES[_draw (aChoices, NAMES.length - 1)],
                                  eType,
                                  MODES[_draw (aChoices, MODES.length - 1)],
                                  _drawValue (aChoices, eType)));
      }
      ret.m_aAttlists.add (aAttlist);
    }
    final int nSpecified = _draw (aChoices, 4);
    for (int i = 0; i < nSpecified; i++)
    {
      final AttDef aDef = ret.getDef (NAMES[_draw (aChoices, NAMES.length - 1)]);
      // only declared attributes, each once
      if (aDef == null || ret.getSpecified (aDef.name ()) != null)
        continue;
      final String sValue;
      if (aDef.mode ().equals ("#FIXED") && _draw (aChoices, 1) == 0)
      {
        // the fixed value, written differently where the type allows it
        sValue = aDef.type () == EType.CDATA ? aDef.rawDefault () : _repad (aChoices, _normalise (aDef.rawDefault (), true));
      }
      else
        sValue = _drawValue (aChoices, aDef.type ());
      ret.m_aSpecified.add (new Attr (aDef.name (), sValue));
    }
    return ret;
  };

  private static int _draw (@NonNull final ChoiceSequence aChoices, final int nMax)
  {
    return (int) aChoices.draw (nMax);
  }

  @NonNull
  private static String _drawPadding (@NonNull final ChoiceSequence aChoices)
  {
    return PADDING[_draw (aChoices, PADDING.length - 1)];
  }

  /**
   * @return The tokens of a normalised value with other white space around and between them
   */
  @NonNull
  private static String _repad (@NonNull final ChoiceSequence aChoices, @NonNull final String sNormalised)
  {
    final StringBuilder aSB = new StringBuilder (_drawPadding (aChoices));
    final String [] aTokens = StringHelper.getExplodedArray (' ', sNormalised);
    for (int i = 0; i < aTokens.length; i++)
    {
      if (i > 0)
        aSB.append (' ').append (_drawPadding (aChoices));
      aSB.append (aTokens[i]);
    }
    return aSB.append (_drawPadding (aChoices)).toString ();
  }

  /**
   * @return A value that is valid for the type, as written in the document
   */
  @NonNull
  private static String _drawValue (@NonNull final ChoiceSequence aChoices, @NonNull final EType eType)
  {
    if (eType == EType.CDATA)
    {
      final StringBuilder aSB = new StringBuilder ();
      final int nPieces = _draw (aChoices, 4);
      for (int i = 0; i < nPieces; i++)
        aSB.append (CDATA_PIECES[_draw (aChoices, CDATA_PIECES.length - 1)]);
      return aSB.toString ();
    }
    final int nTokens = eType == EType.NMTOKENS ? 1 + _draw (aChoices, 2) : 1;
    final StringBuilder aSB = new StringBuilder ();
    for (int i = 0; i < nTokens; i++)
    {
      if (i > 0)
        aSB.append (' ');
      aSB.append (TOKENS[_draw (aChoices, TOKENS.length - 1)]);
    }
    return _repad (aChoices, aSB.toString ());
  }

  /**
   * Attribute-value normalisation of XML 1.0 section 3.3.3 for the values of the generators.
   */
  @NonNull
  private static String _normalise (@NonNull final String sRaw, final boolean bTokenized)
  {
    final StringBuilder aSB = new StringBuilder ();
    int i = 0;
    while (i < sRaw.length ())
    {
      final char c = sRaw.charAt (i);
      if (c == '&')
      {
        // a character reference appends the referenced character, the predefined entity amp its
        // replacement text
        final int nEnd = sRaw.indexOf (';', i);
        final String sRef = sRaw.substring (i + 1, nEnd);
        switch (sRef)
        {
          case "#9":
            aSB.append ('\t');
            break;
          case "#32":
            aSB.append (' ');
            break;
          case "amp":
            aSB.append ('&');
            break;
          default:
            throw new IllegalStateException ("Unexpected reference " + sRef);
        }
        i = nEnd + 1;
      }
      else
      {
        // a white space character is appended as a space
        aSB.append (c == '\t' || c == '\n' || c == '\r' ? ' ' : c);
        i++;
      }
    }
    String ret = aSB.toString ();
    if (bTokenized)
    {
      // leading and trailing spaces (#x20) are discarded, sequences of spaces become one space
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
  private static String _attrDesc (@NonNull final String sName,
                                   @NonNull final String sValue,
                                   @NonNull final String sType,
                                   final boolean bSpecified)
  {
    return sName + "=[" + sValue + "] " + sType + (bSpecified ? " specified" : " defaulted");
  }

  /**
   * @return The expected reported attributes, sorted
   */
  @NonNull
  private static List <String> _expectedAttributes (@NonNull final Sample aSample)
  {
    final List <String> ret = new ArrayList <> ();
    for (final Attr aAttr : aSample.m_aSpecified)
    {
      final AttDef aDef = aSample.getDef (aAttr.name ());
      ret.add (_attrDesc (aAttr.name (),
                          _normalise (aAttr.rawValue (), aDef.type () != EType.CDATA),
                          aDef.type ().m_sSaxType,
                          true));
    }
    for (final String sName : NAMES)
    {
      final AttDef aDef = aSample.getDef (sName);
      if (aDef != null && aDef.hasDefault () && aSample.getSpecified (sName) == null)
        ret.add (_attrDesc (sName, _normalise (aDef.rawDefault (), aDef.type () != EType.CDATA), aDef.type ().m_sSaxType, false));
    }
    Collections.sort (ret);
    return ret;
  }

  /**
   * @return The expected validity errors, sorted: VC Required Attribute and VC Fixed Attribute
   *         Default
   */
  @NonNull
  private static List <String> _expectedErrors (@NonNull final Sample aSample)
  {
    final List <String> ret = new ArrayList <> ();
    if (!aSample.m_bValidating)
      return ret;
    for (final String sName : NAMES)
    {
      final AttDef aDef = aSample.getDef (sName);
      if (aDef == null)
        continue;
      final Attr aAttr = aSample.getSpecified (sName);
      final boolean bTokenized = aDef.type () != EType.CDATA;
      if (aDef.mode ().equals ("#REQUIRED") && aAttr == null)
        ret.add ("required " + sName);
      if (aDef.mode ().equals ("#FIXED") &&
          aAttr != null &&
          !_normalise (aAttr.rawValue (), bTokenized).equals (_normalise (aDef.rawDefault (), bTokenized)))
        ret.add ("fixed " + sName);
    }
    Collections.sort (ret);
    return ret;
  }

  @Test
  public void testDefaultsAndErrorsEqualReference ()
  {
    new PropertyChecker ().setTries (1000).forAll (SAMPLES, aSample -> {
      final List <String> aAttrs = new ArrayList <> ();
      final List <String> aErrors = new ArrayList <> ();
      final PhXmlXMLReader aReader = new PhXmlXMLReader (aSample.m_eFlavour);
      aReader.setFeature ("http://xml.org/sax/features/validation", aSample.m_bValidating);
      aReader.setFeature ("http://xml.org/sax/features/namespaces", aSample.m_bNamespaces);
      aReader.getSettings ().setCharBufferSize (aSample.m_nBufferSize);
      final DefaultHandler aHandler = new DefaultHandler ()
      {
        @Override
        public void startElement (final String sURI, final String sLocalName, final String sQName, final Attributes aAttributes)
        {
          if (!(aAttributes instanceof final Attributes2 aAttributes2))
            throw new AssertionError ("Attributes2 expected");
          for (int i = 0; i < aAttributes2.getLength (); i++)
            aAttrs.add (_attrDesc (aAttributes2.getQName (i),
                                   aAttributes2.getValue (i),
                                   aAttributes2.getType (i),
                                   aAttributes2.isSpecified (i)));
        }

        @Override
        public void error (final SAXParseException ex)
        {
          final String sMsg = ex.getMessage ();
          final Matcher aRequired = REQUIRED.matcher (sMsg);
          final Matcher aFixed = FIXED.matcher (sMsg);
          if (aRequired.matches ())
            aErrors.add ("required " + aRequired.group (1));
          else
            if (aFixed.matches ())
              aErrors.add ("fixed " + aFixed.group (1));
            else
              aErrors.add ("other error: " + sMsg);
        }
      };
      aReader.setContentHandler (aHandler);
      aReader.setErrorHandler (aHandler);
      aReader.parse (new InputSource (new NonBlockingStringReader (aSample.getDocument ())));
      Collections.sort (aAttrs);
      Collections.sort (aErrors);
      assertEquals ("attributes", _expectedAttributes (aSample), aAttrs);
      assertEquals ("validity errors", _expectedErrors (aSample), aErrors);
    });
  }
}
