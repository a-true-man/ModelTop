/**
 * ModelTop custom Blockly blocks.
 *
 * This file is loaded AFTER blockly_compressed.js + blocks_compressed.js.
 * The guard `if (typeof Blockly !== 'undefined')` ensures nothing throws
 * when Blockly is absent (fallback editor handles that case).
 *
 * Block inventory
 * ───────────────
 *  Hook wrappers  : hook_before, hook_after
 *  Return actions : action_return_bool, action_return_string,
 *                   action_return_int, action_return_null
 *  Field ops      : get_field (value), set_field (statement)
 *  Feedback       : show_toast, log_message
 *  Value literals : return_null (value), get_this_object (value)
 *  Legacy         : hook_definition (kept for saved-patch compatibility),
 *                   action_log
 */

(function registerModelTopBlocks() {
  if (typeof Blockly === 'undefined') return;

  // ══════════════════════════════════════════════════════════════════════════
  //  HOOK WRAPPERS — replace the old generic hook_definition
  // ══════════════════════════════════════════════════════════════════════════

  // ── hook_before ────────────────────────────────────────────────────────────
  if (!Blockly.Blocks['hook_before']) {
    Blockly.Blocks['hook_before'] = {
      init: function() {
        this.appendDummyInput()
            .appendField('▶  Before Hook');
        this.appendDummyInput()
            .appendField('Class')
            .appendField(new Blockly.FieldTextInput('com.example.ClassName'), 'CLASS');
        this.appendDummyInput()
            .appendField('Method')
            .appendField(new Blockly.FieldTextInput('methodName'), 'METHOD');
        this.appendDummyInput()
            .appendField('Params')
            .appendField(new Blockly.FieldTextInput(''), 'PARAMS');
        this.appendStatementInput('ACTIONS')
            .setCheck(null)
            .appendField('Actions');
        this.setColour(260);
        this.setTooltip(
          'beforeHookedMethod — fires before the original method. ' +
          'Use Return blocks to skip the original (param.setResult).'
        );
      }
    };
  }

  // ── hook_after ─────────────────────────────────────────────────────────────
  if (!Blockly.Blocks['hook_after']) {
    Blockly.Blocks['hook_after'] = {
      init: function() {
        this.appendDummyInput()
            .appendField('◀  After Hook');
        this.appendDummyInput()
            .appendField('Class')
            .appendField(new Blockly.FieldTextInput('com.example.ClassName'), 'CLASS');
        this.appendDummyInput()
            .appendField('Method')
            .appendField(new Blockly.FieldTextInput('methodName'), 'METHOD');
        this.appendDummyInput()
            .appendField('Params')
            .appendField(new Blockly.FieldTextInput(''), 'PARAMS');
        this.appendStatementInput('ACTIONS')
            .setCheck(null)
            .appendField('Actions');
        this.setColour(230);
        this.setTooltip(
          'afterHookedMethod — fires after the original method. ' +
          'The original return value is accessible via get_field "result" or param.getResult().'
        );
      }
    };
  }

  // ══════════════════════════════════════════════════════════════════════════
  //  RETURN ACTIONS (statement blocks that terminate the action chain)
  // ══════════════════════════════════════════════════════════════════════════

  // ── action_return_bool ─────────────────────────────────────────────────────
  if (!Blockly.Blocks['action_return_bool']) {
    Blockly.Blocks['action_return_bool'] = {
      init: function() {
        this.appendDummyInput()
            .appendField('↩  Return boolean')
            .appendField(new Blockly.FieldDropdown([
              ['true',  'TRUE'],
              ['false', 'FALSE']
            ]), 'VALUE');
        this.setPreviousStatement(true, null);
        this.setNextStatement(false, null);
        this.setColour(200);
        this.setTooltip('Short-circuits the hooked method and returns a boolean.');
      }
    };
  }

  // ── action_return_string ───────────────────────────────────────────────────
  if (!Blockly.Blocks['action_return_string']) {
    Blockly.Blocks['action_return_string'] = {
      init: function() {
        this.appendDummyInput()
            .appendField('↩  Return string')
            .appendField(new Blockly.FieldTextInput(''), 'VALUE');
        this.setPreviousStatement(true, null);
        this.setNextStatement(false, null);
        this.setColour(200);
        this.setTooltip('Short-circuits the hooked method and returns a string.');
      }
    };
  }

  // ── action_return_int ──────────────────────────────────────────────────────
  if (!Blockly.Blocks['action_return_int']) {
    Blockly.Blocks['action_return_int'] = {
      init: function() {
        var numberField;
        try { numberField = new Blockly.FieldNumber(0); }
        catch(e) { numberField = new Blockly.FieldTextInput('0'); }
        this.appendDummyInput()
            .appendField('↩  Return int')
            .appendField(numberField, 'VALUE');
        this.setPreviousStatement(true, null);
        this.setNextStatement(false, null);
        this.setColour(200);
        this.setTooltip('Short-circuits the hooked method and returns an integer.');
      }
    };
  }

  // ── action_return_null (statement) ─────────────────────────────────────────
  //    Keeps backward compatibility; ends the chain by returning null.
  if (!Blockly.Blocks['action_return_null']) {
    Blockly.Blocks['action_return_null'] = {
      init: function() {
        this.appendDummyInput()
            .appendField('↩  Return null');
        this.setPreviousStatement(true, null);
        this.setNextStatement(false, null);
        this.setColour(200);
        this.setTooltip('Short-circuits the hooked method and returns null.');
      }
    };
  }

  // ══════════════════════════════════════════════════════════════════════════
  //  FIELD MANIPULATION
  // ══════════════════════════════════════════════════════════════════════════

  // ── get_field (value output) ───────────────────────────────────────────────
  if (!Blockly.Blocks['get_field']) {
    Blockly.Blocks['get_field'] = {
      init: function() {
        this.appendDummyInput()
            .appendField('🔍 getField')
            .appendField(new Blockly.FieldTextInput('fieldName'), 'FIELD');
        this.setOutput(true, null);
        this.setColour(65);
        this.setTooltip(
          'XposedHelpers.getObjectField(param.thisObject, fieldName)\n' +
          'Connect this to a set_field VALUE input.'
        );
      }
    };
  }

  // ── set_field (statement, accepts any value input) ─────────────────────────
  if (!Blockly.Blocks['set_field']) {
    Blockly.Blocks['set_field'] = {
      init: function() {
        this.appendDummyInput()
            .appendField('✏️ setField')
            .appendField(new Blockly.FieldTextInput('fieldName'), 'FIELD');
        this.appendValueInput('VALUE')
            .setCheck(null)
            .appendField('=');
        this.setPreviousStatement(true, null);
        this.setNextStatement(true, null);
        this.setColour(65);
        this.setTooltip(
          'XposedHelpers.setObjectField(param.thisObject, fieldName, value)\n' +
          'Connect get_this_object, get_field, or return_null to the VALUE input.'
        );
      }
    };
  }

  // ══════════════════════════════════════════════════════════════════════════
  //  DEBUGGING & UI FEEDBACK
  // ══════════════════════════════════════════════════════════════════════════

  // ── show_toast ─────────────────────────────────────────────────────────────
  if (!Blockly.Blocks['show_toast']) {
    Blockly.Blocks['show_toast'] = {
      init: function() {
        this.appendDummyInput()
            .appendField('🍞 Toast')
            .appendField(new Blockly.FieldTextInput('message'), 'MESSAGE');
        this.setPreviousStatement(true, null);
        this.setNextStatement(true, null);
        this.setColour(30);
        this.setTooltip(
          'Shows an Android Toast. Context is obtained from thisObject ' +
          '(if it is a Context) or AndroidAppHelper.currentApplication().'
        );
      }
    };
  }

  // ── log_message ────────────────────────────────────────────────────────────
  if (!Blockly.Blocks['log_message']) {
    Blockly.Blocks['log_message'] = {
      init: function() {
        this.appendDummyInput()
            .appendField('📋 Log')
            .appendField(new Blockly.FieldTextInput('message'), 'MESSAGE');
        this.setPreviousStatement(true, null);
        this.setNextStatement(true, null);
        this.setColour(120);
        this.setTooltip('XposedBridge.log() — visible in the LSPosed log viewer.');
      }
    };
  }

  // ══════════════════════════════════════════════════════════════════════════
  //  VALUE LITERALS
  // ══════════════════════════════════════════════════════════════════════════

  // ── return_null (value output, represents Java null) ──────────────────────
  if (!Blockly.Blocks['return_null']) {
    Blockly.Blocks['return_null'] = {
      init: function() {
        this.appendDummyInput()
            .appendField('⬛ null');
        this.setOutput(true, null);
        this.setColour(200);
        this.setTooltip('The Java/Kotlin null literal — connect to set_field or similar VALUE inputs.');
      }
    };
  }

  // ── get_this_object (value output, represents param.thisObject) ────────────
  if (!Blockly.Blocks['get_this_object']) {
    Blockly.Blocks['get_this_object'] = {
      init: function() {
        this.appendDummyInput()
            .appendField('🎯 thisObject');
        this.setOutput(true, null);
        this.setColour(65);
        this.setTooltip(
          'param.thisObject — the object on which the hooked method was called. ' +
          'Connect to set_field VALUE input.'
        );
      }
    };
  }

  // ══════════════════════════════════════════════════════════════════════════
  //  LEGACY — kept for backward compatibility with saved patches
  // ══════════════════════════════════════════════════════════════════════════

  // ── hook_definition ────────────────────────────────────────────────────────
  if (!Blockly.Blocks['hook_definition']) {
    Blockly.Blocks['hook_definition'] = {
      init: function() {
        this.appendDummyInput()
            .appendField('⚡  Hook');
        this.appendDummyInput()
            .appendField('Class')
            .appendField(new Blockly.FieldTextInput('com.example.ClassName'), 'CLASS');
        this.appendDummyInput()
            .appendField('Method')
            .appendField(new Blockly.FieldTextInput('methodName'), 'METHOD');
        this.appendDummyInput()
            .appendField('Params')
            .appendField(new Blockly.FieldTextInput(''), 'PARAMS');
        this.appendDummyInput()
            .appendField('Timing')
            .appendField(new Blockly.FieldDropdown([
              ['Before', 'before'],
              ['After',  'after']
            ]), 'TIMING');
        this.appendStatementInput('ACTIONS')
            .setCheck(null)
            .appendField('Actions');
        this.setColour(260);
        this.setTooltip('(Legacy) Define a method hook. Prefer hook_before / hook_after for new patches.');
      }
    };
  }

  // ── action_log ─────────────────────────────────────────────────────────────
  if (!Blockly.Blocks['action_log']) {
    Blockly.Blocks['action_log'] = {
      init: function() {
        this.appendDummyInput()
            .appendField('📋  Log')
            .appendField(new Blockly.FieldTextInput('Hook fired!'), 'MESSAGE');
        this.setPreviousStatement(true, null);
        this.setNextStatement(true, null);
        this.setColour(120);
        this.setTooltip('(Legacy) XposedBridge.log(). Prefer log_message for new patches.');
      }
    };
  }

  console.log('ModelTop: custom Blockly blocks registered ✓');
})();
