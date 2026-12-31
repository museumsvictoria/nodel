/**
 * Created by Michael Cartmel.
 */
// customised jquery ajax function for posting JSON
$.postJSON = function(url, data, callback) {
  return jQuery.ajax({
    'type': 'POST',
    'url': url,
    'contentType': 'application/json',
    'data': data,
    'dataType': 'json',
    'success': callback
  });
};

var counter = 0;

$.views.helpers({
  initObj: function (id, value) {
    if(!_.isPlainObject(value)) $.observable(this.data).setProperty(id, {});
    return true;
  },
  initArr: function (id, value) {
    if(!_.isArray(value)) $.observable(this.data).setProperty(id, []);
    return true;
  },
  cleanName: function (value) {
    return value.replace(unicodematch,'');
  },
  genid: function () {
    return counter++;
  },
  idxid: function (idx,id) {
    return !_.isUndefined(idx)? String(idx)+'_'+id : id;
  },
  sanitize: function(value, maxLength, nostrip) {
    var value = JSON.stringify(value, null, 2);
    if (maxLength && value.length > maxLength) {
      value = value.substring(0, maxLength ) + "...";
    }
    if(nostrip){
      return value;
    } else {
      return value.replaceAll(/[<>&]/g, function (c) {
          switch (c) {
              case '<': return '&lt;';
              case '>': return '&gt;';
              case '&': return '&amp;';
          }
      });
    }
  },
  nicetime: function (value, precise, format) {
    if (precise) return moment(value).format('MM-DD HH:mm:ss.SS');
    if (format) return moment(value).format(format);
    else return moment(value).format('Do MMM, h:mm a');
  },
  fromtime: function(value) {
    now = moment();
    if (typeof(value) == 'string') // treat value as an absolute timestamp
      return moment(value).from(now, true);
    else // treat value as a duration in millis
      return moment(now).subtract(value, 'ms').from(now, true);
  },
  srcflt: function(item, i, items) {
    if(this.view.data.flt) {
      return (item[this.props.srch].toLocaleLowerCase().indexOf(encodr(this.view.data.flt.toLocaleLowerCase())) !== -1) && item.seq != 0;
    }
    else return item.seq != 0;
  },
  encodr: function(value){
    return encodr(value);
  },
  initHid: function (id) {
    if((typeof data !== 'undefined') && !(id in this.data)) Object.defineProperty(this.data, id, {enumerable:false, writable:true});
    return true;
  },
  highlight: function(value, sub) {
    sub = sub.replace(new RegExp('[.\\\\+*?\\[\\^\\]$(){}=!<>|:\\-]', 'g'), '\\$&');
    var re = new RegExp("(.*)("+sub+")(.*)","ig");
    return value.replace(re, '$1<strong>$2</strong>$3')
  },
  stringify: function(value){
    return JSON.stringify(value);
  },
  isset: function(value){
    return(!_.isUndefined(value));
  },
  iswithin: function(value, srch){
    return _.isUndefined(srch) || srch === "" || value.toLocaleLowerCase().indexOf(srch) !== -1;
  },
  jsonhighlight: function(json) {
    json = json.replace(/&/g, '&amp;').replace(/</g, '&lt;').replace(/>/g, '&gt;');
    return json.replace(/("(\\u[a-zA-Z0-9]{4}|\\[^u]|[^\\"])*"(\s*:)?|\b(true|false|null)\b|-?\d+(?:\.\d*)?(?:[eE][+\-]?\d+)?)/g, function (match) {
      var cls = 'jsonnumber';
      if (/^"/.test(match)) {
          if (/:$/.test(match)) {
            cls = 'jsonkey';
          } else {
            cls = 'jsonstring';
          }
      } else if (/true|false/.test(match)) {
          cls = 'jsonboolean';
      } else if (/null/.test(match)) {
          cls = 'jsonnull';
      }
      return '<span class="' + cls + '">' + match + '</span>';
    });
  }
});

$.views.converters({
  intToStr: function(value) {
    return "" + value;
  },
  strToInt: function(value) {
    return isNaN(value) || value === '' ? null : parseFloat(value);
  }
});

$.fn.shiftSelectable = function() {
  var $container = this;
  var lastChecked;
  $container.on('click', 'label.multi input[type="checkbox"]', function(e) {
    if(e.shiftKey) {
      e.preventDefault();
    };
  });
  $container.on('mousedown', 'label.multi', function(e) {
    if(!lastChecked) {
        lastChecked = this;
        return;
    }
    var $boxes = $container.find('label.multi');
    if(e.shiftKey) {
        var start = $boxes.index(this),end = $boxes.index(lastChecked);
        var ischecked = $(lastChecked).find('input[type="checkbox"]').prop('checked');
        $boxes.slice(Math.min(start, end), Math.max(start, end) + 1).find('input[type="checkbox"]').prop('checked', ischecked).trigger('change');
        e.preventDefault();
    }
    lastChecked = this;
  });
};

var parseType = function(val, type) {
  switch(type){
    case "number":
      return parseFloat(val);
    case "string":
      return String(val);
    case "boolean":
      return Boolean(val);
  };
  return val;
}

var stringify = function(arg, type) {
  if($.isPlainObject(arg)) return JSON.stringify(arg);
  else if(type=="string") return '"'+arg+'"';
  else return arg;
};

var copyToClipboard = function(str) {
  var el = document.createElement('textarea');
  el.value = str;
  document.body.appendChild(el);
  el.select();
  document.execCommand('copy');
  document.body.removeChild(el);
};

// override json parse and stringify
var json_parse = JSON.parse;
var json_stringify = JSON.stringify;
var encpattern = /(^[0-9]|[^0-9a-zA-Z])/g;
var incpattern = /([^0-9a-zA-Z])/g;
var decpattern = /__([0-9]+)__/g;

var encodr = function(str, inc){
  if(!inc) {
    return str.replace(/\s/g, '').replace(encpattern, function(match, char){
      return '__'+char.charCodeAt(0)+'__';
    });
  } else {
    return str.replace(/\s/g, '').replace(incpattern, function(match, char){
      return '__'+char.charCodeAt(0)+'__';
    });
  }
};

var decodr = function(str){
  return str.replace(decpattern, function(match, code){
    return String.fromCharCode(code);
  });
};

JSON.stringify = function(data) {
  return json_stringify(data, function (key, value) {
    if (value && Object.prototype.toString.call(value) === '[object Object]') {
      var replacement = {};
      for (var k in value) {
        if (Object.hasOwnProperty.call(value, k)) {
          replacement[decodr(k)] = value[k];
        }
      }
      return replacement;
    }
    return value;
  });
};

JSON.parse = function(data) {
  return json_parse(data, function (key, value) {
    if (value && Object.prototype.toString.call(value) === '[object Object]') {
      for (var k in value) {
        if (/(^[0-9]|[^0-9a-zA-Z])/g.test(k) && Object.hasOwnProperty.call(value, k)) {
          value[encodr(k)] = value[k];
          delete value[k];
        }
      }
    }
    return value;
  });
};

// set global ajax timeout and disable cache, and specify JSON parser
$.ajaxSetup({timeout: 30000, cache: false, converters: {"text json": JSON.parse}});

var removeNulls = function(obj){
  var isArray = obj instanceof Array;
  for (var k in obj){
    if (obj[k]==="" || ((typeof obj[k]=="object") && ($.isEmptyObject(obj[k])))) {
      isArray ? obj.splice(k,1) : delete obj[k];
    } else if (typeof obj[k]=="object") removeNulls(obj[k]);
  }
}

var setProps = function(obj, newobj){
  if(newobj instanceof Array) {
    $.observable(obj).refresh(newobj);
  } else {
    for (var k in newobj){
      if(!obj.hasOwnProperty(k)) $.observable(obj).setProperty(k, newobj[k]);
      else if (typeof newobj[k]=="object" && obj.hasOwnProperty(k)) setProps(obj[k], newobj[k]);
      else if (obj.hasOwnProperty(k) && obj[k]!==newobj[k]) $.observable(obj).setProperty(k, newobj[k]);
    }
  }
}

var setInvisible = function(obj){
  if(obj.hasOwnProperty('_$visible')) $.observable(obj).setProperty('_$visible', false);
  for (var k in obj){
    if (typeof obj[k]=="object" && obj.hasOwnProperty(k)) setInvisible(obj[k]);
  }
}

navigator.issmart = (function(){
  var ua= navigator.userAgent;
  x= ua.match(/SMART-TV|ADAPI/i) ? true: false;
  return x;
})();

var updatepadding = function() {
  $('body').css('padding-top',  $('nav.navbar-fixed-top').outerHeight() + 20);
  $('body.hasfooter').css('padding-bottom',  $('footer.navbar-fixed-bottom').outerHeight() + 50);
  $('body > div.alert').css('top',  $('nav.navbar-fixed-top').outerHeight() + 8);
};

var updatemeter = function(el, val) {
  var pxheight = $(el).data('pxheight');
  if(!pxheight) {
    var pxheight = $(el).find('.bar').height() / 100;
    if (pxheight === 0) {
      // The parent or this may be invisible.
      // https://stackoverflow.com/questions/9292529/jquery-height-returns-0-on-a-visible-div-why
      return;
    }
    $(el).data('pxheight', pxheight);
  }
  var width = $(el).data('width');
  if(!width) {
    var width = $(el).find('.bar').width();
    $(el).data('width', width);
  }
  var bar = $(el).data('bar');
  if(!bar) {
    var bar = $(el).find('.bar');
    $(el).data('bar', bar);
  }
  var range = $(el).data('range');
  if(range=='db') var vl = 88*Math.pow(10,val/40);
  else var vl = val;
  if(vl > 100) vl = 100;
  if(vl < 0) vl = 0;
  $(bar).css('clip', 'rect('+((100-vl) * pxheight)+'px, '+width+'px, 100px, 0px)');
  var p = $(el).data('p');
  if(!p) {
    var p = $(el).find('p');
    $(el).data('p', p);
  }
  $(p).text(Math.floor(val));
};

var updatesignal = function(el, val) {
  var range = $(el).data('range');
  if(range=='db') var vl = 88*Math.pow(10,val/40);
  else var vl = val;
  if(vl > 100) vl = 100;
  if(vl < 0) vl = 0;
  $(el).attr('class', function(i, c){
    return c && c.replace(/\bmeter-colour-\S+/g, 'meter-colour-'+Math.round(vl));
  });
};

var getHost = function(url){
  var parser = document.createElement('a');
  parser.href = url;
  var host = parser.host;
  $(parser).remove();
  return host;
}

var getParameterByName = function(name) {
  var url = window.location.href;
  var name = name.replace(/[\[\]]/g, '\\$&');
  var regex = new RegExp('[?&]' + name + '(=([^&#]*)|&|#|$)'),
      results = regex.exec(url);
  if (!results) return null;
  if (!results[2]) return '';
  return decodeURIComponent(results[2].replace(/\+/g, ' '));
}

var getColours = function(){
  $.each(colours, function(key) {
    var dummy = $('<div class="text-'+key+'" style="display: none;"></div>').appendTo('body');
    colours[key] = dummy.css("color");
    dummy.remove();
  });
};

var caretToEnd = function(ele) {
  ele.focus();
  if (typeof window.getSelection != "undefined" && typeof document.createRange != "undefined") {
    var range = document.createRange();
    range.selectNodeContents(ele);
    range.collapse(false);
    var sel = window.getSelection();
    sel.removeAllRanges();
    sel.addRange(range);
  } else if (typeof document.body.createTextRange != "undefined") {
    var textRange = document.body.createTextRange();
    textRange.moveToElementText(ele);
    textRange.collapse(false);
    textRange.select();
  }
}

var alert = function(message, type, duration, body){
  var cls = type || "success";
  duration = _.isNumber(duration) ? duration : 3000;
  clearTimeout($('.alert').stop().data('timer'));
  $('.alert').removeClass('alert-danger alert-success alert-warning').addClass('alert-'+cls).children('div.message').empty().append('<span>'+message+'</span>');
  if(body) {
    body = $('<div/>').text(body).html()
    $('.alert').children('div.message').append('<br/><span class="detail">'+body+'</span>');
  }
  $('.alert').slideDown(function() {
    var elem = $(this);
    if(duration>0) $.data(this, 'timer', setTimeout(function() { elem.slideUp(); }, duration));
  });
  return false;
};

var checkRedirect = function(url) {
  $.get(url, function() {
    $('body').data('redirecttimeout', 0);
    window.location.href = url;
  }).fail(function(e) {
    // check again in one second
    if($('body').data('redirecttimeout')) $('body').data('redirecttimeout', $('body').data('redirecttimeout')+1);
    else $('body').data('redirecttimeout',1);
    $('body').data('redirect', setTimeout(function() { checkRedirect(url); }, 1000));
    alert('Redirecting. Waiting for node to become available ('+$('body').data('redirecttimeout')+')', 'info', 0);
  });
};

// Helper function to escape HTML for safe insertion
var escapeHtml = function(text) {
  return $('<div/>').text(text).html();
};

// Node duplication functions
var buildFileError = function(type, filePath, jqXHR, errorThrown) {
  return {
    type: type,
    path: filePath,
    status: jqXHR.status,
    statusText: jqXHR.statusText,
    errorThrown: errorThrown,
    response: jqXHR.responseText && jqXHR.responseText.substring(0, 500)
  };
};

var waitForNode = function(nodeUrl, maxAttempts, interval, onProgress) {
  maxAttempts = maxAttempts || 30;
  interval = interval || 1000;
  var d = $.Deferred();
  var attempts = 0;

  var poll = function() {
    attempts++;
    if (onProgress) onProgress(attempts);
    $.ajax({
      url: nodeUrl + 'REST/',
      timeout: 3000
    }).done(function() {
      d.resolve();
    }).fail(function(xhr, status, error) {
      if (attempts >= maxAttempts) {
        var errorDetail = xhr.status ? 'HTTP ' + xhr.status + ' ' + (error || xhr.statusText) : status;
        console.error('Node failed to become available:', nodeUrl, 'after', maxAttempts, 'attempts. Last error:', errorDetail);
        d.reject({message: 'Node did not become available after ' + maxAttempts + ' seconds. Last error: ' + errorDetail});
      } else {
        setTimeout(poll, interval);
      }
    });
  };

  poll();
  return d.promise();
};

var copyFile = function(sourceUrl, destUrl, filePath) {
  var d = $.Deferred();

  // Fetch file from source as binary (works for all file types)
  $.ajax({
    url: sourceUrl + 'REST/files/contents?path=' + encodeURIComponent(filePath),
    method: 'GET',
    processData: false,
    xhrFields: {responseType: 'blob'}
  }).done(function(data) {
    var payload = data instanceof Blob ? data : new Blob([data]);

    // Save to destination
    $.ajax({
      url: destUrl + 'REST/files/save?path=' + encodeURIComponent(filePath),
      method: 'POST',
      data: payload,
      processData: false,
      contentType: 'application/octet-stream'
    }).done(function() {
      d.resolve();
    }).fail(function(jqXHR, textStatus, errorThrown) {
      d.reject(buildFileError('save', filePath, jqXHR, errorThrown));
    });
  }).fail(function(jqXHR, textStatus, errorThrown) {
    d.reject(buildFileError('fetch', filePath, jqXHR, errorThrown));
  });

  return d.promise();
};

var copyFilesSequentially = function(sourceUrl, destUrl, files) {
  var d = $.Deferred();
  var results = {success: [], failed: []};
  var currentIndex = 0;

  var copyNext = function() {
    if (currentIndex >= files.length) {
      d.resolve(results);
      return;
    }

    var file = files[currentIndex];
    copyFile(sourceUrl, destUrl, file.path)
      .then(function() {
        results.success.push(file.path);
        currentIndex++;
        copyNext();
      })
      .fail(function(error) {
        console.error('File copy failed:', file.path, error);
        var failure = {
          path: file.path,
          type: error.type,
          status: error.status,
          message: error.errorThrown || error.statusText || 'unknown error'
        };
        results.failed.push(failure);
        if (file.path === 'script.py') {
          d.reject({
            // escaped here because rejection messages end up in alert(), which renders HTML
            message: 'Failed to copy script.py (' + failure.type + (failure.status ? ', HTTP ' + failure.status : '') + '): ' + escapeHtml(failure.message),
            failed: results.failed
          });
          return;
        }
        currentIndex++;
        copyNext();
      });
  };

  copyNext();
  return d.promise();
};

// Filter function to exclude auto-generated and backup files during node duplication
// (matches on the file's basename only - directory prefixes are not considered)
var shouldCopyFile = function(filePath) {
  var fileName = filePath.split('/').pop();
  // Exclude auto-generated files (start with underscore)
  if (fileName.charAt(0) === '_') return false;
  // Exclude script backup files
  if (/^script_backup_.*\.py$/.test(fileName)) return false;
  return true;
};

// Selects and orders the files to copy when duplicating a node: excludes auto-generated
// files, optionally excludes the node configuration (matched by basename, consistent with
// shouldCopyFile), and orders script.py last so the node restart it triggers happens after
// all other files are in place
var filterFilesForDuplication = function(files, includeNodeConfig) {
  return files.filter(function(f) {
    return shouldCopyFile(f.path) && (includeNodeConfig || f.path.split('/').pop() !== 'nodeConfig.json');
  }).sort(function(a, b) {
    // script.py should be copied last
    if (a.path === 'script.py') return 1;
    if (b.path === 'script.py') return -1;
    return 0;
  });
};

var duplicateNode = function(sourceNodeUrl, newNodeName, options, progressCallback) {
  options = options || {};

  var d = $.Deferred();

  // Step 1: Verify source is reachable by getting file list
  // This prevents creating an empty node when source is offline
  $.getJSON(sourceNodeUrl + 'REST/files', function(files) {

    // Step 2: Create empty node on local host
    $.postJSON(proto + '//' + host + '/REST/newNode', JSON.stringify({value: newNodeName}), function() {
      var newNodeUrl = proto + '//' + host + '/nodes/' + encodeURIComponent(getVerySimpleName(newNodeName)) + '/';

      // Step 3: Wait for node to be ready
      waitForNode(newNodeUrl, 30, 1000, function(attempt) {
        progressCallback({current: 0, total: 0, fileName: '', status: 'Initializing node... (' + attempt + ')'});
      }).then(function() {
        if (!files || files.length === 0) {
          d.resolve({url: newNodeUrl, failed: []});
          return;
        }

        // Step 4: Filter and copy files
        var filesToCopy = filterFilesForDuplication(files, options.includeNodeConfig);
        var skippedPaths = files.filter(function(f) { return !shouldCopyFile(f.path); })
                                .map(function(f) { return f.path; });
        if (skippedPaths.length > 0) console.info('Skipping auto-generated/backup file(s) during duplication:', skippedPaths.join(', '));

        copyFilesSequentially(sourceNodeUrl, newNodeUrl, filesToCopy)
          .then(function(results) {
            // the caller decides how to surface partial failures (see resolve payload)
            d.resolve({url: newNodeUrl, failed: results.failed});
          })
          .fail(function(error) {
            d.reject({message: 'Node "' + escapeHtml(newNodeName) + '" was created but is incomplete - ' +
              (error.message || 'failed to copy files') + '. Delete it or retry the copy.'});
          });
      }).fail(function(error) {
        d.reject({message: 'Node "' + escapeHtml(newNodeName) + '" was created but did not initialise: ' +
          (error.message || 'unknown error')});
      });
    }).fail(function(req) {
      var error = 'Failed to create node';
      if (req.responseText) {
        try {
          var message = JSON.parse(req.responseText);
          error = error + ': ' + escapeHtml(message['message'] || message['error'] || JSON.stringify(message));
        } catch(e) {
          // Server returned non-JSON response
          var rawText = req.responseText.substring(0, 200);
          console.error('Server returned non-JSON error response:', rawText);
          error = error + ': ' + escapeHtml(rawText);
        }
      }
      console.error('Node creation failed:', error);
      d.reject({message: error});
    });

  }).fail(function(jqXHR, textStatus, errorThrown) {
    console.error('Failed to get file list from source node:', sourceNodeUrl, jqXHR.status, errorThrown);
    d.reject({message: 'Source node is not reachable'});
  });

  return d.promise();
};

var node = host = nodename = nodedesc = ''; //= opts = '';
var converter = new Markdown.Converter();
var unicodematch = new XRegExp("[^\\p{L}\\p{N}]", "gi");
// Extracts the base node name by stopping at: parentheses "(", double-dash "--", or double-slash "//"
// Examples: "Node Name (v2)" -> "Node Name", "Device--Location" -> "Device", "Service//Type" -> "Service"
var simplematch = /^(.+?)(?:\(| \(| ?--|\/\/|$)/i;
var colours = {'primary':'','success':'','danger':'','warning':'','info':'','default':''};
var throttle = {'logs': {}};
var allowedtxt = ['py','xml','xsl','js','json','html','htm','css','java','groovy','sql','sh','cs','bat','ini','txt','md','cmd'];
var allowedbinary = ['png','jpg','ico','svg','zip','7z','exe'];

// Key code constants for keyboard navigation
var KEY = {
  TAB: 9,
  ENTER: 13,
  CTRL: 17,
  ALT: 18,
  ESCAPE: 27,
  ARROW_UP: 38,
  ARROW_DOWN: 40
};
var nodeList = {'lst':[], 'flt':'', 'end':20, 'hosts':{}};
var nodeListreq = null;
var localsList = {'lst':[], 'flt':'', 'end':20, 'hosts':{}};
var localsListreq = null;

var t0;

$(function() {
  t0 = performance.now();
  host = document.location.hostname + ':' + window.document.location.port;
  proto = location.protocol;
  updateFavicon(host);
  $('.nodel-icon img').attr("src", "data:image/svg+xml;base64,"+generateHostIcon(host));
  $('.nodel-icon a').attr("href", window.document.location.protocol+"//"+host);
  $('.nodel-icon a').attr("title", "Browse this host");
  if(navigator.issmart){
    $('head').append('<style>.fixed-table-body{overflow-y: hidden;} body{zoom: 140%}</style>');
  }
  getColours();

  // get the node name
  getNodeName().then(function() {
    if(node) {
      if($('body').hasClass('core')) {
        $('.navbar-brand a').attr("href", window.document.location.protocol+"//"+host+'/nodes.xml').attr('title', 'Browse Nodel network');
        $('.nodel-icon a').attr("href", window.document.location.protocol+"//"+host+'/').attr('title', 'Browse this host');
      }
      getNodeDetails().then(function(){
        updatepadding();
        $.when(createDynamicElements().then(function(){
          console.log("createDynamicElements took " + (performance.now() - t0)/ 1000.0 + " seconds.");
          convertNames();
          updateConsoleForm();
          updateLogForm();
          updateCharts();
          checkHostList();
          setEvents();
          updateLogs();
          // selecct page
          if(window.location.hash) $("*[data-nav='"+window.location.hash.substring(1)+"']").trigger('click');
          else $('*[data-nav]').first().trigger('click');
          // init scrollable divs
          $('.scrollbar-inner').scrollbar();
          // hide sects by default
          $(".sect").hide();
          // init editor
          initEditor();
          // init toolkit
          initToolkit();
          fillUIPicker();
          populateAuxComponents();
          checkReload();
        }));
      });
    } else {
      $.when(createDynamicElements().then(function(){
        updatepadding();
        if($('div').hasClass("nodel-list"))
          getNodeList().then(refreshNodeList);
        if($('div').hasClass("nodel-locals"))
          getLocalsList().then(refreshLocalsList);
        checkHostList();
        setEvents();
        updateLogForm();
        updateCharts();
        initToolkit();
        checkHostOnline();
        $('*[data-nav]').first().trigger('click');
        $('.nodelistfilter').trigger('focus');
        var filt = getParameterByName('filter');
        if(filt) $('.nodelistfilter').val(filt).trigger('keyup');
      }));
    }
  });

});

var isFileTransfer = function (e) {
  if (e.dataTransfer.types) {
    for (var i=0; i<e.dataTransfer.types.length; i++) {
      if (e.dataTransfer.types[i] == "Files") {
        return true;
      }
    }
  }
  return false;
};

var clearTimers = function(){
  if(!_.isUndefined($('body').data('nodel-console-timer'))) clearTimeout($('body').data('nodel-console-timer'));
  if(!_.isUndefined($('body').data('nodelistTimer'))) clearTimeout($('body').data('nodelistTimer'));
  if(!_.isUndefined($('body').data('timer'))) clearTimeout($('body').data('nodeltimeristTimer'));
}

var getNodeDetails = function(){
  var d = $.Deferred();
  // Relative path : $.getJSON(proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST/', function(data) {
  $.getJSON('REST/', function(data) {
    if(!$('.navbar-brand #title').text()) $('.navbar-brand #title').text(getSimpleName(data.name));
    if(data.desc) $('.nodel-description').html(converter.makeHtml(data.desc));
    $('title').text(getSimpleName(data.name));
    nodename = data.name;
    nodedesc = data.desc;
  }).always(function(){
    d.resolve();
  });
  return d.promise();
};

var initEditor = function(){
  $('.nodel-editor textarea').each(function() {
    var ele = this;
    var editor = CodeMirror.fromTextArea(this, {
      lineNumbers: true,
      matchBrackets: true,
      autoRefresh: true,
      tabSize: 2
    });
    cmResize(editor, {resizableWidth: false});
    var counter = 0;
    editor.on('drop', function(data, e) {
      var file;
      var files;
      // Check if files were dropped
      files = e.dataTransfer.files;
      if (files.length > 0) {
        $(ele).closest('.editor').removeClass('drop');
        counter = 0;
        e.preventDefault();
        e.stopPropagation();
        file = files[0];
        var reader = new FileReader();
        reader.onload = function() {
          var addgrp = $('.editor').closest('.base').find('.addgrp');
          $(addgrp).data('filedata',reader.result);
          $(addgrp).find('.scriptnamval').val(file.name);
          $(addgrp).find('.dropdown').not('.open').find('> button').dropdown('toggle');
        }
        reader.readAsArrayBuffer(file);
        return false;
      }
    });
    editor.on('dragenter', function(data, e) {
      if(isFileTransfer(e)){
        counter++;
        $(ele).closest('.editor').addClass('drop');
      }
    });
    editor.on('dragleave', function(data, e) {
      if(isFileTransfer(e)){
        counter--;
        if (counter === 0) { 
          $(ele).closest('.editor').removeClass('drop');
        }
      }
    });
    editor.setOption("extraKeys", {
      Tab: function Tab(cm) {
        return cm.execCommand("indentMore");
      },
      "Shift-Tab": function ShiftTab(cm) {
        return cm.execCommand("indentLess");
      }
    });
    $(this).data('editor', editor);
    $(ele).closest('.base').find('.picker').data('goto','script.py');
    fillPicker();
  });
};

var initToolkit = function(){
  $('.nodel-toolkit textarea').each(function() {
    var editor = CodeMirror.fromTextArea(this, {
      lineNumbers: true,
      matchBrackets: true,
      autoRefresh: true
    });
    cmResize(editor, {resizableWidth: false})
    editor.setOption('readOnly');
    editor.setOption('mode', 'python');
  });
};

var creaeteFormElements = function(ele){
  var d = $.Deferred();
  var forms = $(ele).data('forms');
  $(ele).html($.templates("#actsigTmpl").render(forms));
  var p = [];
  $(ele).find('[data-type="action"],[data-type="event"]').each(function(i, ele){
    p.push(makeTemplate(ele, $(ele).data('schema')));
  });
  $.when.apply($, p).then(function (){
    convertSchemaNames();
    d.resolve();
  });
  return d;
}

var createDynamicElements = function(){
  var p = [];
  var dynres = $('div[data-nodel]');
  var actions, events;
  $.each(dynres, function(i,ele){
    var d = $.Deferred();
    if($(ele).data('nodel') == 'actsig'){
      var reqs = [];
      // Relative path : reqs.push($.getJSON(proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST/actions', function(list) {
      reqs.push($.getJSON('REST/actions', function(list) {
        actions = list;
      }));
      // Relative path : reqs.push($.getJSON(proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST/events', function(list) {
      reqs.push($.getJSON('REST/events', function(list) {
        events = list;
      }));
      var forms = {"forms":[],"groups":{}};
      $.when.apply($, reqs).then(function (){
        $.each(actions, function(i, act){
          act.title = _.isUndefined(act.title) ? act.name: act.title;
          var schema = {"type":"object", "properties": {"arg": act.schema }};
          ale = {'action': {'type': 'action', 'name': act.name, 'target':'actions/'+act.name+'/call', 'schema':JSON.stringify(schema), 'btntext': act.title, 'btntitle': act.name, 'notitle': true, 'nokeytitle': true}, 'order': act.order, 'title': act.title};
          if(!_.isUndefined(events[i])) {
            events[i].title = _.isUndefined(events[i].title) ? events[i].name: events[i].title;
            var schema = {"type":"object", "properties": {"arg": events[i].schema }};
            $.extend(ale, {'event': {'type': 'event', 'name': events[i].name, 'target':'events/'+events[i].name+'/emit', 'schema':JSON.stringify(schema), 'btntext': events[i].title, 'btntitle': events[i].name, 'notitle': true, 'nokeytitle': true}});
            delete events[i];
          }
          if(act.group) {
            if(_.isUndefined(forms['groups'][act.group])) forms['groups'][act.group] = [];
            forms['groups'][act.group].push(ale);
          } else forms['forms'].push(ale);
        });
        $.each(events, function(i, evt){
          evt.title = _.isUndefined(evt.title) ? evt.name: evt.title;
          var schema = {"type":"object", "properties": {"arg": evt.schema }};
          eve = {'event': {'type': 'event', 'name': evt.name, 'target':'events/'+evt.name+'/emit', 'schema':JSON.stringify(schema), 'btntext': evt.title, 'btntitle': evt.name, 'notitle': true, 'nokeytitle': true}, 'order': evt.order, 'title': evt.title};
          if(evt.group) {
            if(_.isUndefined(forms['groups'][evt.group])) forms['groups'][evt.group] = [];
            forms['groups'][evt.group].push(eve);
          } else forms['forms'].push(eve);
        });
        forms['forms'].sort(function(a, b){
          return a.order > b.order? 1: a.order == b.order? 0: -1;
        });
        $.each(forms['groups'], function(i, group) {
          group.sort(function(a, b){
            return a.order > b.order? 1: a.order == b.order? 0: -1;
          });
        });
        $(ele).data('forms', forms);
        /* auto render when small */
        var formcount = Object.keys(actions).length + Object.keys(events).length;
        if(formcount < 100) {
          creaeteFormElements(ele).then(function(){
            d.resolve();
          });
        } else {
          $(ele).html($.templates("#actsigHoldingTmpl").render());
          $(ele).on('click', 'button.enable', function(){
            $(this).prop('disabled', true);
            $(this).siblings('.loader').show();
            var form = $(this).closest('[data-nodel="actsig"]');
            (function(form) {
              setTimeout(function() {
                creaeteFormElements(form).then(function(){
                  // backfill values
                  for (var i in throttle['logs']) {
                    (function (i) {
                      requestAnimationFrame(function() {
                        process_form(throttle['logs'][i]);
                      });
                    })(i);
                  }
                });
              }, 10);
            })(form);
          });
          d.resolve();
        }
      });
    } else if($(ele).data('nodel') == 'params'){
      // Relative path : $.getJSON(proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST/params/schema', function(data) {
      $.getJSON('REST/params/schema', function(data) {
        if(!_.isEmpty(data)){
          $(ele).data('btntext','Save');
          $(ele).data('btncolour','success');
          $(ele).data('btntitle','Params');
          $(ele).data('target','params/save');
          $(ele).data('source','params');
          $(ele).data('alert','Saved');
          makeTemplate(ele, data).then(function() {
            d.resolve();
          });
        } else {
          $(ele).html('<h6>None</h6>');
          d.resolve();
        }
      }).fail(function(){d.resolve();});
    } else if($(ele).data('nodel') == 'remote'){
      // Relative path : $.getJSON(proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST/remote/schema', function(data) {
      $.getJSON('REST/remote/schema', function(data) {
        if(!_.isEmpty(data)){
          $(ele).data('target','remote/save');
          $(ele).data('source','remote');
          $(ele).data('alert','Saved');
          makeTemplate(ele, data, '#remoteTmpl').then(function() {
            d.resolve();
          });
        } else {
          $(ele).html('<h6>None</h6>');
          d.resolve();
        }
      }).fail(function(){d.resolve();});
    } else if($(ele).data('nodel') == 'toolkit'){
      var ele = this;
      $.get(proto+'//' + host + '/REST/toolkit', function(data) {
        $(ele).find('textarea').val(data['script']);
        d.resolve();
      }).fail(function(){d.resolve();});
    } else if($(ele).data('nodel') == 'diagnostics'){
      $.getJSON(proto+'//'+host+'/REST/diagnostics', function(data) {
        $.getJSON(proto+'//'+host+'/build.json', function(build) {
          $.extend(data, {'build':build});
          $.templates("#diagsTmpl").link(ele, data);
          $(ele).find('.base').addClass('bound');
          d.resolve();
        }).fail(function(){d.resolve();});
      }).fail(function(){d.resolve();});
    } else if($(ele).data('nodel') == 'log'){ 
      $.templates("#logTmpl").link(ele, {'logs':[],'flt':'','hold':false,'init':true,'initcount':'0','end':10});
      $(ele).find('.base').addClass('bound');
      d.resolve();
    } else if($(ele).data('nodel') == 'console'){
      $.templates("#consoleTmpl").link(ele, {'logs':[]});
      $(ele).find('.base').addClass('bound');
      d.resolve();
    } else if($(ele).data('nodel') == 'serverlog'){
      $.templates("#serverlogTmpl").link(ele, {'logs':[]});
      $(ele).find('.base').addClass('bound');
      d.resolve();
    } else if($(ele).data('nodel') == 'list'){
      $.templates("#listTmpl").link(ele, nodeList);
      $(ele).find('.base').addClass('bound');
      d.resolve();
    } else if($(ele).data('nodel') == 'locals'){
      $.templates("#localsTmpl").link(ele, localsList);
      $(ele).find('.base').addClass('bound');
      d.resolve();
    } else d.resolve();
    p.push(d);
  });
  return $.when.apply($, p).promise();
};

var getSimpleName = function(name){
  return simplematch.exec(name)[1];
};

// Mirrors backend Nodel.reduce for node URL path keys.
var reduceNodeNameForPath = function(name){
  var reduced = '';
  var lastChar = '';
  var commentLevel = 0;

  for (var i = 0; i < name.length; i++) {
    var c = name.charAt(i);

    // Handle '(...)' comments (supports nesting).
    if (c === '(') {
      commentLevel += 1;
    } else if (commentLevel > 0) {
      if (c === ')') commentLevel -= 1;
    } else if ((c === '-' && lastChar === '-') || (c === '/' && lastChar === '/')) {
      // Stop at '--' or '//' comment markers.
      break;
    } else if (c.replace(unicodematch, '') !== '') {
      reduced += c;
    } else if (c.charCodeAt(0) > 127 && !(/\s/.test(c))) {
      reduced += c;
    }

    lastChar = c;
  }

  return reduced;
};

var getVerySimpleName = function(name){
  return reduceNodeNameForPath(name);
};

var updateFavicon = function(host){
  var newicon = generateHostIcon(host);
  var link = document.querySelector("link[rel*='icon']") || document.createElement('link');
  link.type = 'image/x-icon';
  link.rel = 'shortcut icon';
  link.href = 'data:image/svg+xml;base64,'+newicon;
  document.getElementsByTagName('head')[0].appendChild(link);
}

var generateHostIcon = function(host) {
  var hash = XXH.h64(host, 0x4e6f64656c).toString(16).padStart(16,'0');
  var options = {
    background: [255, 255, 255, 0],
    margin: 0.1,
    size: 20,
    format: 'svg'
  };
  return new Identicon(hash, options).toString();
}

var updateHost = function(host, targetList) {
  var data = generateHostIcon(host);
  var newhost = {};
  newhost.icon = data;
  newhost.reachable = false;
  newhost.checked = false;
  var hostobj = {}
  hostobj[encodr(host)] = newhost;
  var hosts = $.extend({}, targetList['hosts'], hostobj);
  $.observable(targetList).setProperty('hosts', hosts);
  return hosts;
};

var checkHostList = function(){
  clearTimeout($('body').data('hostlistTimer'));
  var okey = null;
  var ele = $('.nodel-list .base');
  if(ele) {
    var flst = $.view(ele).ctxPrm('flst');
    if(flst) {
      var flstl = flst.slice(0,$.view(ele).data['end']);
      for (var host in nodeList['hosts']) {
        if (nodeList['hosts'].hasOwnProperty(host)) {
          if(nodeList['hosts'][host].checked == false){
            var dhost = decodr(host);
            var ind = flstl.findIndex(function(_ref) {
              return (_ref.host == dhost);
            });
            if(ind > -1){
              okey = host; 
              break;
            }
          }
        }
      }
    }
  }
  if(!okey) {
    for (var host in nodeList['hosts']) {
      if (nodeList['hosts'].hasOwnProperty(host)) {
        if(nodeList['hosts'][host].checked == false){
          okey = host; 
          break;
        }
      }
    }
  }
  if(okey) {
    checkReachable(decodr(okey)).then(function(reachable){
      $.observable(nodeList['hosts'][okey]).setProperty('checked', true);
      if(reachable) $.observable(nodeList['hosts'][okey]).setProperty('reachable', true);
      $('body').data('hostlistTimer', setTimeout(function() { checkHostList(); }, 1000));
    });
  } else {
    $('body').data('hostlistTimer', setTimeout(function() { checkHostList(); }, 1000));
  }
};

var refreshNodeList = function(){
  setTimeout(function(){
    getNodeList().then(function(){
      refreshNodeList();
    })
  }, 2000);
}

var refreshLocalsList = function(){
  setTimeout(function(){
    getLocalsList().then(function(){
      refreshLocalsList();
    })
  }, 2000);
}

var getNodeList = function(filterstr){
  if(!_.isUndefined(filterstr)) $.observable(nodeList['flt'] = filterstr);
  filter = {'filter': nodeList['flt']};
  var d = $.Deferred();
  if(nodeListreq) nodeListreq.abort();
  // test list (for large Nodel networks performance testing)
  //nodeListreq = $.getJSON(proto+'//'+host+'/nodeURLs.json', function(data) {
  nodeListreq = $.postJSON(proto+'//'+host+'/REST/nodeURLs', JSON.stringify(filter), function(data) {
    for (i=0; i<data.length; i++) {
      data[i].host = getHost(data[i].address);
      data[i].name = data[i].node;
      data[i].node = getSimpleName(data[i].node);
      if(_.isUndefined(nodeList['hosts'][encodr(data[i].host)])) updateHost(data[i].host, nodeList);
    }
    $.observable(nodeList['lst']).refresh(data);
  }).always(function(){
    d.resolve();
  });
  return d.promise();
}

var lastLocalNodes = null; // cache of last local nodes list

var getLocalsList = function(){
  var d = $.Deferred();
  if(localsListreq) localsListreq.abort();
  localsListreq = $.getJSON(proto+'//'+host+'/REST',function(info) {
    // info : {started:, nodes: { 'node-name': {}...}}
    lastLocalNodes = info['nodes'];
    applyLocalsFilter();
  }).always(function(){
    d.resolve();
  });
  return d.promise();
}

var applyLocalsFilter = function(filterstr) {
  if(!_.isUndefined(filterstr)) $.observable(localsList['flt'] = filterstr);
  var fltstr = localsList['flt'];
  var localhost = 'localhost';
  var data = lastLocalNodes;
  var filtered = []; // [{name: 'aa-bb-cc', desc:, started:, nodelVersion:, webSocketPort: }...]
  if (!_.isUndefined(data)) {
    var fltstrLower = fltstr.toLowerCase();
    Object.keys(data).forEach(function (key) {
      if (_.isUndefined(fltstr)) {
        filtered.push(data[key]);
      } else {
        var entry = data[key];
        if (entry.name.toLowerCase().indexOf(fltstrLower) > -1) {
          filtered.push(data[key]);
        }
      }
    });
    for (var i=0; i<filtered.length; i++) {
      filtered[i].host = localhost;
      filtered[i].node = getSimpleName(filtered[i].name);
      filtered[i].address = '/nodes/' + encodeURIComponent(getVerySimpleName(filtered[i].name));
      if(_.isUndefined(localsList['hosts'][encodr(localhost)])) {
        var hosts = updateHost(filtered[i].host, localsList);
        hosts[localhost].icon = generateHostIcon(host); // makes it identical to the current host's one
        hosts[localhost].checked = true; // always true
        hosts[localhost].reachable = true; // always true
        $.observable(localsList).setProperty('hosts', hosts);
      }
    }
  }
  $.observable(localsList['lst']).refresh(filtered);
};

var checkReachable = function(host){
  var d = $.Deferred();
  $.ajax({
    url: proto+'//'+host+'/REST',
    timeout: 3000
  }).done(function() {
    d.resolve(true);
  }).fail(function(e,s,t){
    if((e.state() == 'rejected') && (e.statusText == 'error')) d.resolve(true);
    else d.resolve(false);
  });
  return d.promise();
};

var makeTemplate = function(ele, schema, tmpls){
  var d = $.Deferred();
  // patch schema for UI related elements
  var extschema = $.extend({}, {"btntitle": $(ele).data('btntitle')}, {'schema':schema});
  if(!_.isUndefined($(ele).data('btnicon')) && $(ele).data('btnicon') !== '') extschema = $.extend({}, {"btnicon": $(ele).data('btnicon')}, extschema);
  if(!_.isUndefined($(ele).data('btnfaicon')) && $(ele).data('btnfaicon') !== '') extschema = $.extend({}, {"btnfaicon": $(ele).data('btnfaicon')}, extschema);
  if(!_.isUndefined($(ele).data('btntext'))) extschema = $.extend({}, {"btntext": $(ele).data('btntext')}, extschema);
  if(!_.isUndefined($(ele).data('btncolour'))) extschema = $.extend({}, {"btncolour": $(ele).data('btncolour')}, extschema);
  if(!_.isUndefined($(ele).data('btntop'))) extschema = $.extend({}, {"btntop": $(ele).data('btntop')}, extschema);
  if(!_.isUndefined($(ele).data('disabled'))) extschema = $.extend({}, {"disabled": true}, extschema);
  if(!_.isUndefined($(ele).data('nokeytitle'))) extschema = $.extend({}, {"nokeytitle": true}, extschema);
  if(!_.isUndefined($(ele).data('isgrouped'))) extschema = $.extend({}, {"isgrouped": true}, extschema);
  if(!_.isUndefined($(ele).data('notitle')) && $(ele).data('notitle') == true) extschema.title = '';
  // generate
  //console.log(extschema);
  $.views.settings.delimiters("<%", "%>");
  var generatedTemplate = $.templates(tmpls ? tmpls: "#baseTmpl").render(extschema);
  //console.log(generatedTemplate);
  $.views.settings.delimiters("{{", "}}");
  var tmpl = $.templates(generatedTemplate);
  var linkAndResolve = function(data){
    tmpl.link(ele, data);
    $(ele).find('.base').addClass('bound');
    refreshCronFeedback(ele);
    d.resolve();
  };
  if(!(_.isUndefined($(ele).data('source'))) && ($(ele).data('source').charAt(0) != '/')){
    // Relative path : $.getJSON(proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST/'+$(ele).data('source'), function(data) {
    $.getJSON('REST/'+$(ele).data('source'), linkAndResolve);
  } else if(!(_.isUndefined($(ele).data('source'))) && ($(ele).data('source').charAt(0) == '/')){
    // Relative path : $.getJSON(proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST'+$(ele).data('source'), function(data) {
    $.getJSON('REST'+$(ele).data('source'), linkAndResolve);
  } else {
    linkAndResolve({});
  }
  return d.promise();
};

var checkReload = function(){
  var params = {};
  if(!_.isUndefined($('body').data('timer'))) clearTimeout($('body').data('timer'));
  if(!_.isUndefined($('body').data('timestamp'))) params = {timestamp:$('body').data('timestamp')};
  // Relative path : $.getJSON(proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST/hasRestarted', params, function(data) {
  $.getJSON('REST/hasRestarted', params, function(data) {
    if(_.isUndefined($('body').data('timestamp'))){
      $('body').data('timestamp', data.timestamp);
    } else if ($('body').data('timestamp')!=data.timestamp) {
      window.location.reload();
    }
  }).always(function() {
    $('body').data('timer', setTimeout(function() { checkReload(); }, 5000));
  });
};

var convertNames = function(){
  $.each($("[data-showevent]"), function () {
    $(this).addClass('nodel-showevent');
    $(this).data('showevent', $.map($.isArray($(this).data('showevent')) ? $(this).data('showevent') : [$(this).data('showevent')], function(at){
      return at.replace(unicodematch,'');
    }));
  });
  $.each($("[data-event]"), function () {
    $(this).addClass('nodel-event');
    $(this).data('event', $.map($.isArray($(this).data('event')) ? $(this).data('event') : [$(this).data('event')], function(at){
      return at.replace(unicodematch,'');
    }));
  });
  $.each($("[data-status]"), function () {
    $(this).addClass('nodel-status');
    $(this).data('status', $.map($.isArray($(this).data('status')) ? $(this).data('status') : [$(this).data('status')], function(at){
      return at.replace(unicodematch,'');
    }));
  });
  $.each($("[data-render]"), function () {
    $(this).addClass('nodel-render');
    $(this).data('render', $.map($.isArray($(this).data('render')) ? $(this).data('render') : [$(this).data('render')], function(at){
      return at.replace(unicodematch,'');
    }));
  });
};

var convertSchemaNames = function(){
  $.each($("[data-schema]"), function () {
    $(this).addClass('nodel-schema-'+$(this).data('type'));
    $(this).data('name', $.map($.isArray($(this).data('name')) ? $(this).data('name') : [$(this).data('name')], function(at){
      return at.replace(unicodematch,'');
    }));
  });
};

// CRON schedule support (schema format 'cron'), shared by the node UI and custom dashboards.
// The host owns the CRON rules ('REST/cron') so validation, descriptions and execution times
// cannot drift between consumers. 'timezone' is optional (the host timezone applies); 'onresult'
// receives {valid, error, description, timeZone, previous, next, upcoming} or null if unreachable.
var describeCron = function(expression, timezone, onresult) {
  var query = {'expression': expression};
  if(timezone) query['timezone'] = timezone;
  // Relative path : $.getJSON(proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST/cron', query, function(info) {
  $.getJSON('REST/cron', query, function(info) {
    onresult(info);
  }).fail(function() {
    onresult(null);
  });
};

// refreshes the feedback line under a 'format: cron' input (set 'data-timezone' on the
// input to preview against a specific IANA timezone)
var updateCronFeedback = function(ele) {
  var input = $(ele);
  var group = input.closest('.form-group');
  var feedback = group.find('.nodel-cron-feedback').first();
  if(!feedback.length) return;
  var expression = $.trim(input.val());
  if(!expression) {
    group.removeClass('has-error');
    feedback.empty();
    return;
  }
  describeCron(expression, input.data('timezone'), function(info) {
    if($.trim(input.val()) !== expression) return; // superseded while in-flight
    if(!info) { // host unreachable
      group.removeClass('has-error');
      feedback.empty();
    } else if(info.valid) {
      group.removeClass('has-error');
      var text = info.description ? info.description : '';
      // (in the timezone the schedule runs in, which can differ from the browser's)
      if(info.next) text += (text ? ' — ' : '') + 'next: ' + moment.parseZone(info.next).format('ddd D MMM YYYY HH:mm') + ' (' + info.timeZone + ')';
      feedback.text(text);
    } else {
      group.addClass('has-error');
      feedback.text(info.error ? info.error : 'Invalid CRON expression');
    }
  });
};

// for the cron inputs within an element that were just shown or filled in, other than by typing
var refreshCronFeedback = function(ele) {
  $(ele).find('input.nodel-cron').each(function() { updateCronFeedback(this); });
};

var setEvents = function(){
  $('body').on('input change', 'input.nodel-cron', function () {
    var ele = this;
    if(!_.isFunction($(ele).data('cronrefresh'))) {
      $(ele).data('cronrefresh', _.debounce(function() { updateCronFeedback(ele); }, 300));
    }
    $(ele).data('cronrefresh')();
  });
  $(window).on('resize', function () {
    updatepadding();
  });
  $(window).on('orientationchange', function () {
    if(!_.isUndefined(window.navigator.standalone) && window.navigator.standalone){
      setTimeout(function(){ updatepadding(); }, 200);
    }
  });
  $('body').on('touchend touchcancel',':not(input)', function (e) {
    if(navigator.issmart) $('body').removeClass('touched');
  });
  $('body').on('touchstart',':not(input)', function (e) {
    if(navigator.issmart) $(this).trigger('click');
  });
  $('body').on('input','input[type=range]input[data-action]', function (e){
    var ele = $(this);
    data = getAction(this);
    if(!_.isFunction($(this).data('throttle'))) {
      $(ele).data('throttle', _.throttle(function(act, ar) {
        callAction(act, ar);
      }, 250));
    }
    $(ele).data('throttle')(data.action, data.arg);
  });

  /**
   * Long Press
   *
   * 1) mouse event flow
   *  - mousedown -> mouseup -> click
   *  - mousedown -> mouseleave
   *
   * 2) touch event flow
   *  - touchstart -> touchend
   *  - touchmove
   *
   * 3) Panel's webview
   *  - click touchend
   *  - "mousedown touchstart" : When quickly clicking, can be called 2x, which causes problem.
   *  - click touchend
   *
   * 4) Desktop's chrome
   *  - mousedown touchstart
   *  - click touchend
   *
   */

  function callNudgeAction(jqObj, weight) {
    var direction = $(jqObj).hasClass('nudge-up') ? 'up' : 'down';
    var inputRangeEl = $(jqObj).siblings('input[type=range]input[data-action]');
    var curVal = parseFloat($(inputRangeEl).val());
    var step = parseFloat($(inputRangeEl).attr('step'));
    var nudgeVal = parseFloat($(inputRangeEl).data('nudge'));
    // Note: nudge should be equal or greater than step and multiple of step
    nudgeVal = !nudgeVal ? step : (nudgeVal < step ? step : nudgeVal);
    var newVal = direction === 'down' ? (curVal - nudgeVal * weight) : (curVal + nudgeVal * weight);
    $(inputRangeEl).val(newVal).trigger('input');
  }

  function makeNudgeInputActive(jqObj, active) {
    var inputRangeEl = $(jqObj).siblings('input[type=range]input[data-action]');
    if (!active) {
      $(inputRangeEl).removeClass('active');
    } else {
      $(inputRangeEl).addClass('active');
    }
  }

  $('body').on('mousedown touchstart', '.nudge', function(e) {
    // check if already existing to prevent issues
    var timerId_ = $(this).data('timerId');
    var intervalId_ = $(this).data('intervalId');
    if (timerId_ || intervalId_) {
      return;
    }

    var that = this;
    var timerId = setTimeout(function() {
      // creat timer
      clearTimeout(timerId);
      $(that).data('timerId', null);
      // create interval
      var intervalId = setInterval(function() {
        callNudgeAction(that, 1);
      }, 200);
      $(that).data('intervalId', intervalId);
      // should make sibling <input> active
      makeNudgeInputActive(that, true);
    }, 300);
    $(that).data('timerId', timerId);
  });

  $('body').on('mouseleave', '.nudge', function(e) {
    var timerId = $(this).data('timerId');
    var intervalId = $(this).data('intervalId');
    if (timerId) {
      clearTimeout(timerId);
      $(this).data('timerId', null);
    }
    if (intervalId) {
      clearInterval(intervalId);
      $(this).data('intervalId', null);
      // should make sibling <input> inactive
      makeNudgeInputActive(this, false);
    }
  });

  $('body').on('click touchend','.nudge', function (e) {
    e.stopPropagation(); e.preventDefault();
    var timerId = $(this).data('timerId');
    var intervalId = $(this).data('intervalId');

    if (timerId) { // Long press not activated
      callNudgeAction(this, 1);
      clearTimeout(timerId);
      $(this).data('timerId', null);
    }
    if (intervalId) { // Long press activated
      clearInterval(intervalId);
      $(this).data('intervalId', null);
      // should make sibling <input> inactive
      makeNudgeInputActive(this, false);
    }
  });

  $('body').on('touchstart mousedown touchend touchcancel mouseup','input[type=range]input[data-action]', function (e) {
    if($.inArray(e.type, ['touchstart','mousedown']) > -1) $(this).addClass('active');
    else $(this).removeClass('active');
  });
  $('body').on('touchstart mousedown touchend touchcancel mouseup','*[data-actionon]*[data-actionoff]', function (e) {
    e.stopPropagation(); e.preventDefault();
    data = getAction(this);
    if($.inArray(e.type, ['touchstart','mousedown']) > -1) $(this).addClass('active');
    else $(this).removeClass('active');
    callAction(data.action, data.arg);
  });
  function handleSelectButtons(element) {
    if ($(element).attr('disabled') || $(element).hasClass('btn-success')) {
      return;
    }
    var data = getAction(element);
    if(data.action) {
      var jqParent = $(element).parent('.btn-group-vertical');
      // disable all buttons
      jqParent.find('.btn-of-groups').not($(element)).attr('disabled', 'disabled');
      $.each($.isArray(data.action) ? data.action : [data.action], function(i, act){
        $.postJSON('REST/actions/' + encodeURIComponent(act) + '/call', data.arg, function () {
          console.log(act + " - Success");
          // enable all buttons
          jqParent.find('.btn-of-groups').attr('disabled', null);
          jqParent.find('.btn-of-groups').removeClass('btn-success').addClass('btn-default');
          $(element).removeClass('btn-default').addClass('btn-success');
        }).fail(function (e, s) {
          var errTxt = s;
          if (e.responseText) errTxt = s + "\n" + e.responseText;
          console.log("exec - Error:\n" + errTxt, "error");
          // enable all buttons
          jqParent.find('.btn-of-groups').attr('disabled', null);
        });
      });
    }
  }
  $('body').on('click', '*[data-arg], *[data-action]:not(.spectrum-color-picker)', function (e) {
    e.stopPropagation(); e.preventDefault();
    if(!$('body').hasClass('touched')) {
      if(navigator.issmart) $('body').addClass('touched');
      data = getAction(this);
      if(data.action) {
        if(data.confirm){
          $('#confirmlabel').text(data.confirmtitle);
          $('#confirmtext').text(data.confirmtext);
          $('#confirmaction').data('confirmaction', data.action);
          $('#confirmaction').data('arg', data.arg);
          if((data.confirm == 'code') && ($('#confirmcodesrc').val().length)) {
            $('#confirmkeypad').show();
            $('#confirmaction').attr('disabled','disabled');
          } else {
            $('#confirmkeypad').hide();
            $('#confirmaction').removeAttr('disabled');
          }
          $('#confirm').modal('show');
        } else {
          // handle dynamic buttons
          if ($(this).hasClass('btn-of-groups')) {
            handleSelectButtons(this)
            return;
          }
          callAction(data.action, data.arg);
        }
        $(this).parents('.btn-select.open').find('.dropdown-toggle').dropdown('toggle');
      }
    }
  });
  $('body').on('click','#confirmaction', function (e) {
    e.stopPropagation(); e.preventDefault();
    if(!$('body').hasClass('touched')) {
      if(navigator.issmart) $('body').addClass('touched');
      callAction($(this).data('confirmaction'), $(this).data('arg'));
      $('#confirm').modal('hide');
    };
  });
  $('body').on('click','*[data-link-event]', function (e) {
    e.stopPropagation(); e.preventDefault();
    var ele = $(this);
    var newWindow = window.open(proto+'//'+host);
    // Relative path : $.getJSON(proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST/remote', function(data) {
    $.getJSON('REST/remote', function(data) {
      if (!_.isUndefined(data['events'][$(ele).data('link-event')])) {
        var lnode = data['events'][$(ele).data('link-event')]['node'];
        if(lnode!==''){
          newWindow.location = proto+'//'+host+'/?filter='+lnode;
          $.postJSON(proto+'//'+host+'/REST/nodeURLsForNode',JSON.stringify({'name':lnode}), function(data) {
            if (!_.isUndefined(data[0]['address'])){
              newWindow.location = data[0]['address'];
            }
          });
        }
      }
    });
  });
  $('body').on('click','*[data-link-node]', function (e) {
    e.stopPropagation(); e.preventDefault();
    var ele = $(this);
    var lnode = $(ele).data('link-node');
    var newWindow = window.open(proto+'//'+host);
    if(lnode!==''){
      newWindow.location = proto+'//'+host+'/?filter='+lnode;
      $.postJSON(proto+'//'+host+'/REST/nodeURLsForNode',JSON.stringify({'name':lnode}), function(data) {
        if (!_.isUndefined(data[0]['address'])){
          newWindow.location = data[0]['address'];
        }
      });
    }
  });
  $('body').on('click','*[data-link-url]', function (e) {
    e.stopPropagation(); e.preventDefault();
    window.open($(this).data('link-url'));
  });
  $('body').on('click', '*[data-nav]', function (e) {
    e.preventDefault();
    var id = $(this).data('nav');
    $('*[data-nav]').parents('li').removeClass('active');
    $('*[data-nav="'+id+'"]').parents('li').addClass('active');
    $("[data-section]").hide();
    $("[data-section="+id+"]").show();
    history.replaceState(undefined, undefined, '#'+id);
    $("[data-section="+id+"]").find('.nodel-console').scrollTop(999999);
  });
  $('body').on('click', '#confirmkeypad *[data-keypad]', function () {
    var number = $(this).data('keypad');
    if(number==-1){
      $("#confirmcode").val(function() {
        return this.value.slice(0, -1);
      });
    } else {
      $("#confirmcode").val(function() {
          return this.value + number;
      });
    }
    if($("#confirmcode").val() == $("#confirmcodesrc").val()) $('#confirmaction').removeAttr('disabled');
    else $('#confirmaction').attr('disabled','disabled');
  });
  $('#confirm').on('hidden.bs.modal', function () {
    $("#confirmcode").val('');
  });
  $('body').on('submit', function (e) {
    e.preventDefault();
  });
  $('body').on('change','.advancedmode', function(){
    if($(this).is(":checked")) {
      $('.nodel-actsig').find('.nodel-schema-event .base').each(function(i, ele){
        $.observable($.view($(ele)).data).setProperty('_$grpeditable', true);
      });
    } else {
      $('.nodel-actsig').find('.nodel-schema-event .base').each(function(i, ele){
        $.observable($.view($(ele)).data).setProperty('_$grpeditable', false);
      });
    }
  });
  $('body').on('click','*[data-form] button[type="submit"]', function (e) {
    if(e.shiftKey) {
      e.preventDefault();
      copyToClipboard($(this).attr('title'));
      alert('Copied to clipboard');
    }
    if($(this).hasClass('disabled')) {
      e.preventDefault();
    }
  });
  $('body').on('submit','*[data-form]', function (e) {
    e.stopPropagation(); e.preventDefault();
    if(!$('body').hasClass('touched')) {
      if(navigator.issmart) $('body').addClass('touched');
      var tosend = JSON.parse(JSON.stringify($.view(this).data));
      removeNulls(tosend);
      //console.log(tosend);
      var nme = $(this).parent().data('btntitle');
      var alt = $(this).parent().data('alert');
      // Relative path : $.postJSON(proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST/'+$(this).parent().data('target'), JSON.stringify(tosend), function () {
      $.postJSON('REST/'+$(this).parent().data('target'), JSON.stringify(tosend), function () {
        console.log(nme+': success');
        if(alt) alert(alt);
      }).fail(function(e){
        alert('Error', 'danger', 7000, e.responseText);
      });
    }
  });
  $('body').on("click", ".del", function() {
    $.observable($.view(this).get("array").data).remove($.view(this).getIndex(),1);
  });
  $('body').on("click", ".up", function() {
    $.observable($.view(this).get("array").data).move($.view(this).getIndex(),$.view(this).getIndex()-1,1);
  });
  $('body').on("click", ".down", function() {
    $.observable($.view(this).get("array").data).move($.view(this).getIndex(),$.view(this).getIndex()+1,1);
  });
  $('body').on("click", ".add", function(e) {
    $.observable($.view(this).data[$(this).data('for')]).insert($.view(this).data[$(this).data('for')].length,{});
  });
  $('body').on("keydown", ".nodel-console", function(e) {
    var charCode = e.charCode || e.keyCode;
    if ((charCode !== 16) && (charCode !== 17) && (charCode !== 18) && (!e.ctrlKey) && (!e.shiftKey) && (!e.altKey)) {
      var ele = $(this).find('.consoleinput').not(':focus');
      if(ele.length) {
        caretToEnd(ele.get(0));
      }
    }
  });
  $('body').on("keydown", ".nodel-console .consoleinput", function(e) {
    var charCode = e.charCode || e.keyCode;
    if ((charCode === 13) || (charCode === 38) || (charCode === 40)) {
      return false;
    }
  });
  $('body').on("keyup", ".nodel-console .consoleinput", function(e) {
    var charCode = e.charCode || e.keyCode;
    if (charCode === 13) {
      var text = $(this).text().replace(/\u00A0/g, ' ');
      if(text){
        $(this).empty();
        var arg = JSON.stringify({code: text});
        // Relative path : $.postJSON(proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST/exec', arg, function(data){
        $.postJSON('REST/exec', arg, function(data){
        }).fail(function(e, s) {
          console.log('Console error: ' + s);
        }).always(function(e){
          updateConsoleForm();
        });
        if(_.isUndefined($.data(this, 'history'))) $.data(this, 'history', []);
        $.data(this, 'current', -1);
        $.data(this, 'history').unshift(text);
      }
    } else if ((charCode === 38) || (charCode === 40)) {
      if(!_.isUndefined($.data(this, 'history'))) {
        if(_.isUndefined($.data(this, 'current'))) $.data(this, 'current', -1);
        var current = $.data(this, 'current');
        if ((charCode === 38) && (current+1 < $.data(this, 'history').length)) {
          $.data(this, 'current', current+1);
          $(this).text(($.data(this, 'history')[current+1]));
          caretToEnd($(this)[0]);
        } else if (charCode === 40) {
          if(current > 0) {
            $.data(this, 'current', current-1);
            $(this).text(($.data(this, 'history')[current-1]));
            caretToEnd($(this)[0]);
          } else {
            $.data(this, 'current', -1);
            $(this).empty();
          }
        }
      }
    }
  });
  $('body').on("click", ".nodel-remote .remoteselectall", function(e) {
    var data = $.view(this).data;
    var grp = ($(this).hasClass('action')) ? 'actions' : 'events';
    for (i in data[grp]) {
      $.observable(data[grp][i]).setProperty('_$checked', $(this).prop('checked'));
    }
  });
  $('body').on("click", ".nodel-remote .remotenodecopy", function(e) {
    var data = $.view(this).data;
    var grp = ($(this).hasClass('action')) ? 'actions' : 'events';
    var nme = data['_$filldown'];
    for (i in data[grp]) {
      if(data[grp][i]['_$checked'] == true) $.observable(data[grp][i]).setProperty('node', nme);
    }
  });
  $('.nodel-remote').shiftSelectable();
  $('body').on('keydown', 'input.node, input.event, input.action', function(e) {
    var charCode = e.charCode || e.keyCode;
    if(charCode == 13) {
      var ele = $(this).siblings('div.autocomplete');
      if(ele.length !== 0){
        e.preventDefault();
      }
    } else if((charCode == 40) || (charCode == 38)) {
      e.preventDefault();
    } else if(charCode == 27) {
      $(this).siblings('div.autocomplete').remove();
    }
  });
  $('body').on('keyup', 'input.node', function(e) {
    var charCode = e.charCode || e.keyCode;
    if((charCode == 40) || (charCode == 38) || (charCode == 13)) {
      if(($(this).siblings('div.autocomplete').length == 0) && (charCode == 13)) return true;
      e.preventDefault();
      var ele = $(this).siblings('div.autocomplete');
      if(ele.length !== 0){
        if((charCode == 40) || (charCode == 38)) {
          if($(ele).find('li.active').length != 0) {
            var sub = $(ele).find('li.active');
            if (charCode == 40) {
              if($(sub).next().length !== 0){
                $(sub).removeClass('active');
                $(sub).next().addClass('active');
              }
            } else {
              if($(sub).prev().length !== 0){
                $(sub).removeClass('active');
                $(sub).prev().addClass('active');
              }
            }
          } else {
            $(ele).find("li").first().addClass('active');
          }
        } else {
          $(ele).find('li.active').trigger('mousedown');
        }
      }
    } else if ([9,27,16,17,18,37,39].indexOf(charCode) === -1) {
      if(e.ctrlKey || e.altKey) return true;
      var srchstr = $(this).val();
      var srchflt = srchstr.replace(new RegExp('[.\\\\+*?\\[\\^\\]$(){}=!<>|:\\-]', 'g'), '\\$&');
      var ele = this;
      // TODO: change to basic standalone function
      getNodeList($(this).val()).then(function(){
        var data = nodeList.lst;
        if ((data.length == 1) && (srchstr == data[0].node)) $(ele).siblings('div.autocomplete').remove();
        else if(data.length > 0) {
          if(!$(ele).siblings('div.autocomplete').length) $(ele).after('<div class="autocomplete"><ul></ul></div>');
          var list = $(ele).siblings('div.autocomplete').children('ul');
          $(list).empty();
          $.each(data, function(key, value) {
            var re = new RegExp("(.*)("+srchflt+")(.*)","ig");
            var val = value.node.replace(re, '$1<strong>$2</strong>$3')
            $('<li>'+val+'</li>').data('address', value.address).appendTo(list);
            return key < 20;
          });
        } else $(ele).siblings('div.autocomplete').remove();
      });
    }
  });
  $('body').on('keyup', 'input.event, input.action', function(e) {
    var charCode = e.charCode || e.keyCode;
    if((charCode == 40) || (charCode == 38) || (charCode == 13)) {
      if(($(this).siblings('div.autocomplete').length == 0) && (charCode == 13)) return true;
      e.preventDefault();
      var ele = $(this).siblings('div.autocomplete');
      if(ele.length !== 0){
        if((charCode == 40) || (charCode == 38)) {
          if($(ele).find('li.active').length != 0) {
            var sub = $(ele).find('li.active');
            if (charCode == 40) {
              if($(sub).next().length !== 0){
                $(sub).removeClass('active');
                $(sub).next().addClass('active');
              }
            } else {
              if($(sub).prev().length !== 0){
                $(sub).removeClass('active');
                $(sub).prev().addClass('active');
              }
            }
          } else {
            $(ele).find("li").first().addClass('active');
          }
        } else {
          $(ele).find('li.active').trigger('mousedown');
        }
      }
    } else if ([9,27,16,17,18,37,39].indexOf(charCode) === -1) {
      if(e.ctrlKey || e.altKey) return true;
      var srchstr = $(this).val()
      var srchflt = srchstr.replace(new RegExp('[.\\\\+*?\\[\\^\\]$(){}=!<>|:\\-]', 'g'), '\\$&');
      var ele = this;
      var type = $(this).hasClass("event") ? 'events' : 'actions';
      var node = $.view(this).data.node;
      getNodeList(node).then(function(){
        $.each($(this).data('reqs'), function(key,value){ value.abort() });
        var reqs=[];
        var actsigs=[];
        var data = $.grep(nodeList.lst, function(v) {
          return v.node == node;
        });
        if(data.length > 0){
          $.each(data, function(key, value) {
            reqs.push($.getJSON(proto+'//'+value.host+'/nodes/'+encodeURIComponent(value.node)+'/REST/'+type, function(data) {
              $.each(data, function(key, value) {
                if(value.name.search(new RegExp(srchflt, "ig")) >= 0 ||
                  (!_.isUndefined(value.title) && value.title.search(new RegExp(srchflt, "ig")) >= 0)) {
                  actsigs.push({'name':value.name, 'title':value.title, 'group':value.group});
                }
              });
            }));
          });
          $.when.apply($, reqs).then(function (){
            if ((actsigs.length == 1) && (srchstr == actsigs[0])) $(ele).siblings('div.autocomplete').remove();
            else if(actsigs.length > 0) {
              if(!$(ele).siblings('div.autocomplete').length) $(ele).after('<div class="autocomplete"><ul></ul></div>');
              var list = $(ele).siblings('div.autocomplete').children('ul');
              $(list).empty();
              $.each(actsigs, function(key, value) {
                var re = new RegExp("(.*)("+srchflt+")(.*)","ig");
                var val = value.name.replace(re, '$1<strong>$2</strong>$3');
                if(!_.isUndefined(value.title)) {
                  var ctx = value.title.replace(re, '$1<strong>$2</strong>$3') + (value.group ? '<br/><span>['+value.group+'] '+val+'</span>' : '<br/><span>' +val+'</span>');
                } else {
                  var ctx = val + (value.group ? '<br/><span>['+value.group+']</span>' : '');
                }
                $(list).append('<li data-value="'+value.name+'">'+ctx+'</span></li>');
                return key < 20;
              });
            } else $(ele).siblings('div.autocomplete').remove();
          });
          $(ele).data('reqs', reqs);
        } else $(ele).siblings('div.autocomplete').remove();
      });
    }
  });
  $('body').on('mouseenter', 'div.autocomplete ul li', function() {
    $(this).parent().find('.active:not(:hover)').removeClass('active');
    $(this).addClass('active');
  });
  $('body').on('mousedown touchstart', 'div.autocomplete ul li', function() {
    if($(this).closest('div.autocomplete').siblings('input').hasClass('goto')) {
      window.open($(this).data()['address']);
    } else {
      var data = $.view(this).data;
      var fld = $(this).closest('div.autocomplete').siblings('input').data('link');
      if(!fld) fld = '_$filldown';
      if(!_.isUndefined($(this).data('value'))) $.observable(data).setProperty(fld, $(this).data('value'));
      else $.observable(data).setProperty(fld, $(this).text());
    }
    $(this).closest('div.autocomplete').remove();
  });
  $('body').on('focusout', 'input.node, input.event, input.action', function() {
    $(this).siblings('div.autocomplete').remove();
  });
  $('body').on("click", ".nodel-remote .remotefill", function(e) {
    var data = $.view(this).data;
    var grp = ($(this).hasClass('action')) ? 'actions' : 'events';
    var fld = (grp == 'actions') ? 'action' : 'event';
    var ele = this;
    $.each(data[grp], function(nme, val){
      if(val['_$checked'] == true){
        var lnode = val.node;
        getNodeList(lnode).then(function(){
          var data = $.grep(nodeList.lst, function(v) {
            return v.node == lnode;
          });
          if(data.length > 0){
            $.each($(ele).data('reqs_'+nme), function(k,value){ value.abort() });
            var reqs=[];
            var strs=[];
            $.each(data, function(key, value) {
              var parser = document.createElement('a');
              parser.href = value.address;
              var host = parser.host;
              $(parser).remove();
              var lnode = value.node;
              reqs.push($.getJSON(proto+'//'+host+'/nodes/'+encodeURIComponent(lnode)+'/REST/'+grp, function(data) {
                $.each(data, function(key, value) {
                  strs.push(value.name);
                });
              }));
            });
            $.when.apply($, reqs).then(function (){
              if(strs.length != 0){
                var fs = FuzzySet(strs, true, 1, 1);
                var data = $.view(ele).data;
                var res = fs.get(decodr(nme), null, 0.5);
                if(res) {
                  $.observable(data[grp][nme]).setProperty(fld, res[0][1])
                }
              }
            });
            $(ele).data('reqs_'+nme, reqs);
          }
        });
      }
    });
  });
  $('body').on('click', '.script_default', function() {
    var ele = $(this).closest('.base').find('.picker');
    $(ele).val("script.py");
    $(ele).trigger('change');
  });
  $('body').on('change', '.picker', function() {
    var ele = $(this).closest('.base');
    $(ele).find('.script_save, .script_delete').prop("disabled", true);
    var editor = $(ele).find('textarea').data('editor');
    if(editor) {
      editor.setOption('readOnly', 'nocursor');
      var path = $(ele).find('.picker').val();
      $(ele).find('textarea').data('path', path);
      // Relative path : $.get(proto+'//' + host + '/nodes/' + encodeURIComponent(node) + '/REST/files/contents?path=' +encodeURIComponent(path), function (data) {
      $.get('REST/files/contents?path=' +encodeURIComponent(path), function (data) {
        switch(path.split('.').pop()){
          //'sh'
          case 'js':
          case 'json':
            editor.setOption("mode", "javascript");
            break;
          case 'xml':
          case 'xsl':
          case 'html':
          case 'htm':
            editor.setOption("mode", "xml");
            break;
          case 'css':
            editor.setOption("mode", "css");
            break;
          case 'java':
            editor.setOption("mode", "clike");
            break;
          case 'groovy':
            editor.setOption("mode", "groovy");
            break;
          case 'sql':
            editor.setOption("mode", "sql");
            break;
          case 'sh':
            editor.setOption("mode", "shell");
            break;
          case 'py':
            editor.setOption("mode", "python");
            break;
          default:
            editor.setOption("mode", "txt");
        }
        if(allowedtxt.indexOf(path.split('.').pop()) > -1) {
          editor.getDoc().setValue(data);
          editor.setOption('readOnly', false);
          $(ele).find('.script_save, .script_delete').prop("disabled", false);
        } else if(allowedbinary.indexOf(path.split('.').pop()) > -1) {
          editor.getDoc().setValue('binary file');
          $(ele).find('.script_delete').prop("disabled", false);
        }
      }, 'text' /* to get plain text instead of object */ ).fail(function(e){
        alert("Error loading file: "+path, "danger", 7000, e.responseText);
      });
    }
  });
  $('body').on('click', '.script_save', function() {
    var ele = $(this).closest('.base');
    $(ele).find('.script_save, .script_delete').prop("disabled", true);
    var editor = $(ele).find('textarea').data('editor');
    editor.setOption('readOnly', 'nocursor');
    editor.save();
    var path = $(ele).find('textarea').data('path');
    // use different method to save main script
    if(path == 'script.py') {
      // Relative path : url = proto+'//' + host + '/nodes/' + encodeURIComponent(node) + '/REST/script/save';
      url = 'REST/script/save';
      payload = JSON.stringify({'script': $(ele).find('textarea').val() });
      $.postJSON(url, payload, function (data) {
        alert("File saved: "+path);
      }).fail(function(e){
        alert("Error saving file: "+path, "danger", 7000, e.responseText);
      }).always(function(){
        editor.setOption('readOnly', false);
        $(ele).find('.script_save, .script_delete').prop("disabled", false);
      });
    } else {
      // Relative path : url = proto+'//' + host + '/nodes/' + encodeURIComponent(node) + '/REST/files/save?path=' +encodeURIComponent(path);
      url = 'REST/files/save?path=' +encodeURIComponent(path);
      payload = $('#field_script').val();
      payload = $(ele).find('textarea').val();
      $.ajax({url:url, type:"POST", data:payload, contentType:"application/octet-stream", success: function (data) {
        alert("File saved: "+path);
      }}).fail(function(e){
        alert("Error saving file: "+path, "danger", 7000, e.responseText);
      }).always(function(){
        editor.setOption('readOnly', false);
        $(ele).find('.script_save, .script_delete').prop("disabled", false);
      });
    }
  });
  $('body').on('click', '.script_delete', function() {
    var ele = $(this).closest('.base');
    $(ele).find('.script_save, .script_delete').prop("disabled", true);
    var editor = $(ele).find('textarea').data('editor');
    editor.setOption('readOnly', 'nocursor');
    var path = $(ele).find('textarea').data('path');
    if((path != 'script.py') && (confirm("Are you sure?"))) {
      // Relative path : $.get(proto+'//' + host + '/nodes/' + encodeURIComponent(node) + '/REST/files/delete?path=' +encodeURIComponent(path), function (data) {
      $.get('REST/files/delete?path=' +encodeURIComponent(path), function (data) {
        editor.getDoc().setValue('');
        $(ele).find('.picker').val('');
        alert("File deleted: "+path);
        fillPicker();
        fillUIPicker();
      }).fail(function(e){
        alert("Error deleting file: "+path, "danger", 7000, e.responseText);
      }).always(function(){
        $(ele).find('.script_save, .script_delete').prop("disabled", false);
        editor.setOption('readOnly', false);
      });
    } else {
      $(ele).find('.script_save, .script_delete').prop("disabled", false);
      editor.setOption('readOnly', false);
    }
  });
  $('body').on('keyup', '.scriptnamval', function(e) {
    var charCode = e.charCode || e.keyCode;
    if(charCode == 13) $(this).closest('form').find('.scriptsubmit').click();
  });
  $('body').on('click', '.scriptsubmit', function(e) {
    e.preventDefault();
    var ele = $(this).closest('.base');
    var path = $(ele).find('.scriptnamval').val();
    var grp = $(ele).find('.addgrp');
    if(allowedtxt.concat(allowedbinary).indexOf(path.split('.').pop()) > -1) {
      // Relative path : var url = proto+'//' + host + '/nodes/' + encodeURIComponent(node) + '/REST/files/save?path=' +encodeURIComponent(path);
      var url = 'REST/files/save?path=' +encodeURIComponent(path);
      var dta = '';
      var prc = true;
      if($(grp).data('filedata') !== null) {
        dta = $(grp).data('filedata');
        prc = false;
      }
      $.ajax({url:url, type:"POST", data:dta, processData:prc, contentType:"application/octet-stream", success: function (data) {
        $(ele).find('.open > button').dropdown('toggle');
        alert('File added');
        $(ele).find('.picker').data('goto', path);
        fillPicker();
        fillUIPicker();
      }}).fail(function (req) {
        if (req.statusText != "abort") {
          alert('File add failed', 'danger', 7000, JSON.parse(req.responseText));
        }
      });
      return false;
    } else {
      alert('Invalid file name, must end with: ' + allowedtxt.concat(allowedbinary).join(', '), 'danger');
    }
  });
  $('body').on('keydown', '.nodel-editor', function(e) {
    if (e.ctrlKey || e.metaKey) {
      if (String.fromCharCode(e.which).toLowerCase() == 's') {
        e.preventDefault();
        $(this).find('.script_save').click();
      }
    }
  });
  $('body').on('shown.bs.dropdown', '.nodel-editor .addgrp', function () {
    $(this).find('.scriptnamval').get(0).focus();
  });
  $('body').on('hidden.bs.dropdown', '.nodel-editor .addgrp', function () {
    $(this).find('.scriptnamval').val(null);
    $(this).data('filedata', null);
  });
  $('body').on('shown.bs.dropdown', '.srchgrp', function () {
    $(this).find('.node').val(null).get(0).focus();
  });
  $('body').on('shown.bs.dropdown', '.edtgrp', function () {
    $(this).find('.renamenode').val(nodename).get(0).focus();
  });
  $('body').on('keyup', '.renamenode', function(e) {
    var charCode = e.charCode || e.keyCode;
    if(charCode == 13) $(this).closest('.form').find('.renamenodesubmit').click();
  });
  $('body').on('click', '.renamenodesubmit', function (e) {
    var nodenameraw = $(this).closest('.form').find('.renamenode').val();
    if(nodename != nodenameraw) {
      if(confirm('Are you sure?')) {
        var nodenameNew = JSON.stringify({"value": nodenameraw});
        // Relative path : $.postJSON(proto+'//' + host + '/nodes/' + encodeURIComponent(node) + '/REST/rename', nodenameNew, function (data) {
        $.postJSON('REST/rename', nodenameNew, function (data) {
          alert("Rename successful, redirecting", "success", 0);
          clearTimers();
          checkRedirect(proto+'//' + host + '/nodes/' + encodeURIComponent(getVerySimpleName(nodenameraw)));
        }).fail(function(e){
          alert("Error renaming node", "danger", 7000, e.responseText);
        });
      }
    }
  });
  $('body').on('click', '.restartnodesubmit', function (e) {
    // Relative path : $.get(proto+'//' + host + '/nodes/' + encodeURIComponent(node) + '/REST/restart', function (data) {
    $.get('REST/restart', function (data) {
      alert("Restarting, please wait", "success", 7000);
    }).fail(function(e){
      alert("Error restarting", "danger", 7000, e.responseText);
    });
  });
  $('body').on('click', '.deletenodesubmit', function (e) {
    if(confirm('Are you sure?')) {
      // Relative path : $.getJSON(proto+'//' + host + '/nodes/' + encodeURIComponent(node) + '/REST/remove?confirm=true', function (data) {
      $.getJSON('REST/remove?confirm=true', function (data) {
        alert("Delete successful, redirecting", "success", 0);
        clearTimers();
        setTimeout(function() { window.location.href = proto+'//' + host; }, 3000);
      }).fail(function(e){
        alert("Error deleting", "danger", 7000, e.responseText);
      });
    }
  });

  // Helper function to clear template selection state
  function clearTemplateSelection(input, clearValue) {
    input.removeData('templateSelection');
    input.siblings('.template-autocomplete').remove();
    // Remove selection card and checkbox (siblings of input's parent div)
    input.parent().siblings('.template-selection-card').remove();
    input.parent().siblings('.copy-config-option').remove();
    // Show the input wrapper again
    input.parent().show();
    if (clearValue) input.val('');
  }

  // Helper function to build warning message for failed API sources
  function buildSourceWarning(recipesFailed, nodesFailed) {
    var warnings = [];
    if (recipesFailed) warnings.push('recipes');
    if (nodesFailed) warnings.push('nodes');
    return warnings.length > 0 ? 'Could not load ' + warnings.join(' or ') : null;
  }

  // Helper function to render selection card (replaces search field when selection made)
  function renderTemplateSelectionCard(input, selection) {
    var $parent = input.parent();

    // Clear existing selection UI
    $parent.siblings('.template-selection-card').remove();
    $parent.siblings('.copy-config-option').remove();

    // Hide the search input
    $parent.hide();

    var isRecipe = selection.type === 'recipe';
    var name, icon, label;
    // build the detail via DOM APIs (never string-concatenated HTML): name, host and
    // address originate from network discovery and must not be treated as markup
    var detail = $('<div class="card-detail text-muted"/>');

    if (isRecipe) {
      var parts = selection.path.split('/');
      name = parts.pop();
      icon = 'fa-book text-success';
      label = 'Recipe';
      if (parts.length > 0) detail.text(parts.join('/'));
    } else {
      var baseName = getSimpleName(selection.name);
      var secondaryInfo = selection.name.substring(baseName.length).trim();
      name = baseName;
      icon = 'fa-copy text-info';
      label = 'Duplicate from';
      if (secondaryInfo) detail.append($('<span/>').text(secondaryInfo), '<br>');
      if (selection.host) detail.append($('<span class="card-host"/>').text(selection.host));
    }

    var card = $('<div class="template-selection-card"/>').append(
      $('<div class="card-header"/>').append(
        $('<span class="card-type"/>').append($('<i/>').addClass('fa ' + icon), ' ' + label),
        $('<a href="#" class="card-change"><i class="fa fa-times"></i></a>')),
      $('<div class="card-body"/>').append(
        $('<div class="card-name"/>').text(name),
        detail.contents().length > 0 ? detail : null));

    // attribute set via .attr() (quote-safe); omitted entirely when there is no
    // address so the CSS clickable affordance only appears when clicking works.
    // only http(s) addresses are wired up: discovery metadata must never supply a
    // scheme (e.g. javascript:) that the card-body click would hand to window.open
    if (!isRecipe && selection.address && /^https?:\/\//i.test(selection.address)) {
      card.attr('data-address', selection.address);
    }

    $parent.after(card);

    // Add config checkbox for node duplication only
    if (!isRecipe) {
      card.after($('<label class="copy-config-option">' +
        '<input type="checkbox" class="include-node-config"> ' +
        'Copy configuration&nbsp;<span class="text-muted">(parameters &amp; bindings)</span>' +
      '</label>'));
    }
  }

  $('body').on('shown.bs.dropdown', '.nodel-add .addgrp', function () {
    var ele = this;
    // Clear and focus node name input
    $(ele).find('.nodenamval').val(null).get(0).focus();
    // Clear template search and reset selection state
    var templateInput = $(ele).find('.unified-template-search');
    clearTemplateSelection(templateInput, true);

    // Cancel any in-flight search work for this input.
    var state = getTemplateSearchState(templateInput);
    clearTimeout(state.timeoutId);
    abortIfInFlight(state.nodeXhr);
    state.nodeXhr = null;

    // Refresh recipes list when opening the add-node UI.
    // This keeps the cache reasonably fresh for users who add recipes while the nodehost is running.
    refreshRecipesList(true);
  });

  // Handle header click on selection card - return to search mode
  $('body').on('click', '.template-selection-card .card-header', function(e) {
    e.preventDefault();
    var input = $(this).closest('.template-selection-card').siblings().find('.unified-template-search');
    if (input.length === 0) {
      console.warn('Template search input not found when clearing selection');
      return;
    }
    clearTemplateSelection(input, true);
    input.focus();
  });

  // Handle body click on node selection card - open source node in new tab
  $('body').on('click', '.template-selection-card .card-body', function(e) {
    var address = $(this).closest('.template-selection-card').data('address');
    if (address) {
      e.preventDefault();
      if (!window.open(address, '_blank'))
        alert('Popup blocked - open the source node manually: ' + escapeHtml(address), 'warning');
    }
  });

  // Unified template search for add node modal
  var RECIPES_LIST_TTL_MS = 60 * 1000;
  var recipesListCache = {data: null, fetchedAtMs: 0, xhr: null};

  function refreshRecipesList(force) {
    var now = Date.now();

    if (!force && recipesListCache.data && (now - recipesListCache.fetchedAtMs) < RECIPES_LIST_TTL_MS) {
      return $.Deferred().resolve(recipesListCache.data).promise();
    }

    // If a refresh is forced, cancel any in-flight request so we fetch the latest.
    if (force && recipesListCache.xhr) {
      recipesListCache.xhr.abort();
      recipesListCache.xhr = null;
    }

    // Reuse any in-flight request.
    if (recipesListCache.xhr) return recipesListCache.xhr;

    var xhr = $.getJSON(proto+'//' + host + '/REST/recipes/list');
    recipesListCache.xhr = xhr;

    xhr.done(function(data) {
      recipesListCache.data = data || [];
      recipesListCache.fetchedAtMs = Date.now();
    }).always(function() {
      if (recipesListCache.xhr === xhr) recipesListCache.xhr = null;
    });

    return xhr;
  }

  function getTemplateSearchState($input) {
    var state = $input.data('unifiedTemplateSearchState');
    if (!state) {
      state = {timeoutId: null, nodeXhr: null};
      $input.data('unifiedTemplateSearchState', state);
    }
    return state;
  }

  function abortIfInFlight(xhr) {
    if (xhr && xhr.readyState !== 4) xhr.abort();
  }

  $('body').on('keyup', '.unified-template-search', function(e) {
    var charCode = e.charCode || e.keyCode;
    // Skip navigation keys
    if ([KEY.TAB, KEY.ESCAPE, KEY.CTRL, KEY.ALT, KEY.ARROW_UP, KEY.ARROW_DOWN, KEY.ENTER].indexOf(charCode) !== -1) return;

    var $ele = $(this);
    var state = getTemplateSearchState($ele);
    var searchVal = $ele.val();

    // Clear selection state when typing (but not the autocomplete dropdown or value)
    $ele.removeData('templateSelection');
    $ele.parent().siblings('.template-selection-card').remove();
    $ele.parent().siblings('.copy-config-option').remove();

    clearTimeout(state.timeoutId);
    state.timeoutId = setTimeout(function() {
      // If search is empty, just remove dropdown
      if (searchVal.length < 1) {
        $ele.siblings('.template-autocomplete').remove();
        return;
      }

      // Query both APIs in parallel, handle failures independently
      var recipeXhr = refreshRecipesList(false);
      // Use network-wide discovery via nodeURLs
      abortIfInFlight(state.nodeXhr);
      var nodeXhr = $.postJSON(proto+'//' + host + '/REST/nodeURLs', JSON.stringify({'filter': searchVal}));
      state.nodeXhr = nodeXhr;

      // Track state: null = pending, array = completed (success or fail)
      var recipes = null;
      var nodes = null;
      var recipesFailed = false;
      var nodesFailed = false;

      function renderResults() {
        // Wait until both requests have completed (success or failure)
        if (recipes === null || nodes === null) return;

        // Clear request pointer if this is the active one
        if (state.nodeXhr === nodeXhr) state.nodeXhr = null;

        // Discard stale results if input has changed since request was made
        if ($ele.val() !== searchVal) return;

        // Filter client-side
        var searchLower = searchVal.toLowerCase();
        var filteredRecipes = recipes.filter(function(r) {
          return r.path.toLowerCase().indexOf(searchLower) !== -1;
        }).slice(0, 10);

        var filteredNodes = nodes.filter(function(n) {
          var hay = (n.name || n.node || '').toLowerCase();
          return hay.indexOf(searchLower) !== -1;
        }).slice(0, 10);

        // Remove old dropdown only when we have new results ready
        $ele.siblings('.template-autocomplete').remove();

        // Show warning if APIs failed but we have no results to show
        if (filteredRecipes.length === 0 && filteredNodes.length === 0) {
          var warning = buildSourceWarning(recipesFailed, nodesFailed);
          if (warning) {
            $ele.after('<div class="template-autocomplete"><ul><li class="section-header text-warning">' + warning + '</li></ul></div>');
          }
          return;
        }

        // Build dropdown (use unique class to avoid generic autocomplete handler)
        $ele.after('<div class="template-autocomplete"><ul></ul></div>');
        var list = $ele.siblings('.template-autocomplete').children('ul');

        // Show warning header if any API failed
        var warning = buildSourceWarning(recipesFailed, nodesFailed);
        if (warning) {
          $('<li class="section-header text-warning">' + warning + '</li>').appendTo(list);
        }

        // Add recipes section
        if (filteredRecipes.length > 0) {
          $('<li class="section-header">Recipes</li>').appendTo(list);
          $.each(filteredRecipes, function(i, recipe) {
            var parts = recipe.path.split('/');
            var name = parts.pop();
            var category = parts.join('/');
            var nameEscaped = escapeHtml(name);
            var categoryEscaped = escapeHtml(category);
            var html = nameEscaped + (category ? '<br><span>' + categoryEscaped + '</span>' : '');
            $('<li>' + html + '</li>')
              .data('type', 'recipe')
              .data('path', recipe.path)
              .appendTo(list);
          });
        }

        // Add nodes section
        if (filteredNodes.length > 0) {
          $('<li class="section-header">Existing Nodes</li>').appendTo(list);
          $.each(filteredNodes, function(i, node) {
            // Extract just host:port from URL (e.g., "192.168.1.69:8085")
            var nodeHost = node.address.replace(/https?:\/\/([^\/]+).*/, '$1');
            var nodeNameEscaped = escapeHtml(node.node);
            var nodeHostEscaped = escapeHtml(nodeHost);
            var html = nodeNameEscaped + '<br><span>' + nodeHostEscaped + '</span>';
            $('<li>' + html + '</li>')
              .data('type', 'node')
              .data('address', node.address)
              .data('name', node.name)
              .data('host', nodeHost)
              .appendTo(list);
          });
        }
      }

      recipeXhr.done(function(data) {
        recipes = data || [];
        renderResults();
      }).fail(function(xhr, status, error) {
        // Ignore aborts (e.g. forced refresh due to UI open)
        if (status === 'abort') return;
        console.warn('Recipe search failed:', status, error);
        recipes = recipesListCache.data || [];
        recipesFailed = true;
        renderResults();
      });

      nodeXhr.done(function(data) {
        // /REST/nodeURLs returns an array of node URL objects
        nodes = (data || []).map(function(entry) {
          // Normalise to the shape used by the template search UI
          var rawName = entry.name || entry.node || '';
          return {
            name: rawName,
            node: entry.node || getSimpleName(rawName),
            address: entry.address
          };
        });
        renderResults();
      }).fail(function(xhr, status, error) {
        // Ignore aborts when the user types quickly
        if (status === 'abort') return;
        console.warn('Node search failed:', status, error);
        nodes = [];
        nodesFailed = true;
        renderResults();
      });
    }, 200); // 200ms debounce
  });
  // Keyboard navigation for unified template search
  $('body').on('keydown', '.unified-template-search', function(e) {
    var charCode = e.charCode || e.keyCode;
    var autocomplete = $(this).siblings('.template-autocomplete');
    if (autocomplete.length === 0) return;

    var items = autocomplete.find('li:not(.section-header)');
    var active = autocomplete.find('li.active');
    var index = items.index(active);

    switch(charCode) {
      case KEY.ARROW_DOWN:
        e.preventDefault();
        if (index < items.length - 1) {
          items.removeClass('active');
          items.eq(index + 1).addClass('active');
        } else if (index === -1 && items.length > 0) {
          items.eq(0).addClass('active');
        }
        break;
      case KEY.ARROW_UP:
        e.preventDefault();
        if (index > 0) {
          items.removeClass('active');
          items.eq(index - 1).addClass('active');
        }
        break;
      case KEY.ENTER:
        if (active.length > 0) {
          e.preventDefault();
          active.trigger('mousedown');
        }
        break;
      case KEY.ESCAPE:
        autocomplete.remove();
        break;
    }
  });
  function handleTemplateSelection(e) {
    e.preventDefault();
    e.stopPropagation();
    var $li = $(this);
    var $autocomplete = $li.closest('.template-autocomplete');
    var input = $autocomplete.siblings('.unified-template-search');
    var isRecipe = $li.data('type') === 'recipe';

    var selection = isRecipe
      ? {type: 'recipe', path: $li.data('path')}
      : {type: 'node', address: $li.data('address'), name: $li.data('name'), host: $li.data('host')};

    input.val(isRecipe ? selection.path : selection.name);
    input.data('templateSelection', selection);
    renderTemplateSelectionCard(input, selection);
    $autocomplete.remove();
  }
  $('body').on('mousedown touchstart', '.unified-template-search + .template-autocomplete ul li:not(.section-header)', handleTemplateSelection);
  $('body').on('keyup', '.nodenamval', function(e) {
    var charCode = e.charCode || e.keyCode;
    if(charCode == KEY.ENTER) $(this).closest('form').find('.nodeaddsubmit').click();
  });
  $('body').on('click', '.nodeaddsubmit', function(e) {
    var ele = $(this).closest('.base');
    var $btn = $(ele).find('.nodeaddsubmit');
    $btn.prop('disabled', true);
    var nodenameraw = $(ele).find('.nodenamval').val();

    if (!nodenameraw) {
      alert('Please enter a node name', 'warning');
      $btn.prop('disabled', false);
      return;
    }

    // Check unified template search selection
    var templateInput = $(ele).find('.unified-template-search');
    var selection = templateInput.data('templateSelection');
    var typedValue = (templateInput.val() || '').trim();

    if (selection && selection.type === 'node') {
      // Duplicate from existing node
      var includeConfig = $(ele).find('.include-node-config').is(':checked');
      var duplicateOptions = { includeNodeConfig: includeConfig };
      var duplicateAlertShown = false;
      duplicateNode(selection.address, nodenameraw, duplicateOptions, function() {
        if (duplicateAlertShown) return;
        duplicateAlertShown = true;
        alert('Duplicating node...', 'info', 0);
      }).then(function(result) {
        $(ele).find('.open > button').dropdown('toggle');
        if (result.failed && result.failed.length > 0) {
          // skip the automatic redirect: it would dismiss this warning before
          // the user can read it (a redirect overwrites or navigates away the
          // shared alert element), silently hiding the incomplete copy
          var failedDetails = result.failed.map(function(f) {
            return escapeHtml(f.path) + ' (' + escapeHtml(f.message) + ')';
          }).join(', ');
          // the link is DOM-built and serialised so the URL is attribute-safe
          // (escapeHtml does not escape quotes, so it cannot be used in href="...")
          var openLink = $('<div/>').append($('<a/>').attr('href', result.url).text('Open the new node')).html();
          alert('Node created with ' + result.failed.length + ' file(s) failed to copy: ' + failedDetails +
            '. ' + openLink, 'warning', 0);
          $btn.prop('disabled', false);
        } else {
          checkRedirect(result.url);
        }
      }).fail(function(error) {
        alert(error.message || 'Node duplication failed', 'danger');
        $btn.prop('disabled', false);
      });
    } else {
      // Create from recipe (use selection path or fall back to typed value)
      var nodename = {"value": nodenameraw};
      var recipePath = selection && selection.type === 'recipe' ? selection.path : typedValue;

      if (recipePath) {
        nodename["base"] = recipePath;
      }
      $.postJSON(proto+'//' + host + '/REST/newNode', JSON.stringify(nodename), function() {
        $(ele).find('.open > button').dropdown('toggle');
        checkRedirect(proto+'//' + host + '/nodes/' + encodeURIComponent(getVerySimpleName(nodenameraw)));
      }).fail(function(req){
        if(req.statusText!="abort"){
          var error = 'Node add failed';
          if(req.responseText) {
            try {
              var message = JSON.parse(req.responseText);
              error = error + '<br/>' + escapeHtml(message['message'] || message['error'] || 'Unknown error');
            } catch(e) {
              error = error + '<br/>' + escapeHtml(req.responseText.substring(0, 200));
            }
          }
          alert(error, 'danger');
          $btn.prop('disabled', false);
        }
      });
    }
    //return false;
  });
  // fancy panel highlighter
  $('body').on('show.bs.collapse', '[class*="nodel-"] .panel-collapse', function(e){
    if ($(this).is(e.target)) {
      $('.panel.panel-default').removeClass('panel-primary');
      $(this).parent('.panel').addClass('panel-primary');
      var base = $(this).closest('.panel');
      if($(base).hasClass('isgrouped')){
        base = $(base).find('.base');
        $(base).each(function(){ $.observable($.view(this).data).setProperty('_$grpvisible', true)});
      } else {
        if($(this).parents('.base.bound').length){
          $.observable($.view(base).data).setProperty('_$visible', true);
        }
      }
      refreshCronFeedback(this);
    }
  });
  $('body').on('hide.bs.collapse', '[class*="nodel-"] .panel-collapse', function(e){
    if ($(this).is(e.target)) {
      $('.panel.panel-default').removeClass('panel-primary');
      $(this).closest('.panel').parent().closest('.panel.panel-default:not(".collapsed")').addClass('panel-primary');
    }
  });
  $('body').on('hidden.bs.collapse', '[class*="nodel-"] .panel-collapse', function(e){
    if ($(this).is(e.target)) {
      var ele = this;
      setTimeout(function(){
        if(!$(ele).hasClass('in')){
          var base = $(ele).closest('.panel');
          if($(base).hasClass('isgrouped')){
            base = $(base).find('.base');
            $(base).each(function(){ 
              $.observable($.view(this).data).setProperty('_$grpvisible', false);
            });
          } else {
            if(!$(base).siblings('.panel').children('.in').length) {
              if($(ele).parents('.base.bound').length){
                setInvisible($.view(base).data);
              }
            }
          }
        }
      }, 0);
    }
  });
  $('body').on('click', '[class*="nodel-"] .panel-heading', function(e){
    if (!$(this).parent('.panel').hasClass('panel-primary') && !$(this).hasClass('collapsed')) {
      e.stopPropagation();
      $('.panel.panel-default').removeClass('panel-primary');
      $(this).parent('.panel').addClass('panel-primary');
    }
  });
  $('body').on('focus', 'input, button', function() {
    if ($(this).closest('.panel').length && !$(this).closest('.panel').hasClass('panel-primary')) {
      $('.panel.panel-default').removeClass('panel-primary');
      $(this).closest('.panel').addClass('panel-primary');
    } else if (!$(this).closest('.panel').length) {
      $('.panel.panel-default').removeClass('panel-primary');
    }
  });
  $('body').on('keydown', function(e) {
    var charCode = e.charCode || e.keyCode;
    if((charCode == 40) || (charCode == 38) || (charCode == 13) || (charCode == 27)) {
      var ele = $(this).find('div.nodel-list');
      if(ele.length !== 0){
        e.preventDefault();
        if((charCode == 40) || (charCode == 38)) {
          var sub = $(ele).find('a.list-group-item.active');
          var nxt;
          if($(sub).length != 0) {
            if (charCode == 40) {
              nxt = $(sub).nextAll('a.list-group-item:first');
              if($(nxt).length !== 0){
                $(sub).removeClass('active');
                $(nxt).addClass('active');
              }
            } else {
              nxt = $(sub).prevAll('a.list-group-item:first');
              if($(nxt).length !== 0){
                $(sub).removeClass('active');
                $(nxt).addClass('active');
              }
            }
            if($(nxt).length !== 0) {
              var difft = $(nxt).get(0).getBoundingClientRect().top - parseFloat($('body').css('padding-top')) - 20;
              if(difft < 0) {
                $(window).scrollTop($(window).scrollTop() + difft);
              }
              var diffb = $(nxt).get(0).getBoundingClientRect().top - $(window).height() + $(nxt).outerHeight() + parseFloat($('body').css('padding-bottom')) + 20;
              if(diffb > 0) {
                $(window).scrollTop($(window).scrollTop() + diffb);
              }
            }
          } else {
            $(ele).find("a.list-group-item").first().addClass('active');
          }
        } else if (charCode == 13) {
          if((e.target.tagName.toLowerCase() == 'body') || ($(e.target).hasClass('nodelistfilter'))) {
            if($(ele).find('a.list-group-item.active').length){
              $(ele).find('a.list-group-item.active').removeClass('active').get(0).click();
            }
          }
        } else {
          $(ele).find('a.list-group-item.active').removeClass('active');
        }
      }
    }
  });
  $('body').on('keyup','.nodelistfilter', function(e){
    var charCode = e.charCode || e.keyCode;
    if((charCode !== 40) && (charCode !== 38) && (charCode !== 13) && (charCode !== 27)) {
      var filterstr = $(this).val();
      getNodeList(filterstr);
    };
  });
  $('body').on('keyup','.localslistfilter', function(e){
    var charCode = e.charCode || e.keyCode;
    if((charCode !== 40) && (charCode !== 38) && (charCode !== 13) && (charCode !== 27)) {
      var filterstr = $(this).val();
      applyLocalsFilter(filterstr);
    };
  });  
  $('body').on('click','.nodel-list .listmore', function(){
    var ele = $(this).closest('.base').find('.nodelistshow');
    $(ele).find('option:selected').prop('selected', false).next().prop('selected', true);
    $(ele).trigger('change');
  });
  $('body').on('click','.nodel-locals .listmore', function(){
    var ele = $(this).closest('.base').find('.localslistshow');
    $(ele).find('option:selected').prop('selected', false).next().prop('selected', true);
    $(ele).trigger('change');
  });  
  $('body').on('keydown','input', function(e){
    var charCode = e.charCode || e.keyCode;
    if(charCode == 27) {
      $(this).parents('.dropdown.open').find('.dropdown-toggle').dropdown('toggle');
    }
  });
  $('body').on('mousedown', function (e) {
    if($(e.target).closest('.dropdown-menu').length){
      $('body').one('mouseup', function (e) {
        $('.dropdown').not('.bootstrap-select').one('hide.bs.dropdown', function (e) {
          return false;
        });
      });
    }
  });
  document.onvisibilitychange = function() { 
    if(!document.hidden) throttleLogProcess();
  };
};

var getAction = function(ele){
  var arg = '';
  var action = '';
  var confirm = false;
  var confirmtitle = 'Confirm';
  var confirmtext = 'Are you sure you would like to continue?';
  if (!_.isUndefined($(ele).data('arg-type'))) var type = $(ele).data('arg-type')
  else type = false;
  if (!_.isUndefined($(ele).data('actionon')) && !_.isUndefined($(ele).data('actionoff'))) {
    if ($(ele).hasClass('active')) action = $(ele).data('actionoff');
    else action = $(ele).data('actionon');
    if(!_.isUndefined($(ele).data('confirm'))) {
      confirm = $(ele).data('confirm');
      if(!_.isUndefined($(ele).data('confirmtitle'))) confirmtitle = $(ele).data('confirmtitle');
      if(!_.isUndefined($(ele).data('confirmtext'))) confirmtext = $(ele).data('confirmtext');
    }
  }
  else if (!_.isUndefined($(ele).data('action'))) {
    action = $(ele).data('action');
    if(!_.isUndefined($(ele).data('confirm'))) {
      confirm = $(ele).data('confirm');
      if(!_.isUndefined($(ele).data('confirmtitle'))) confirmtitle = $(ele).data('confirmtitle');
      if(!_.isUndefined($(ele).data('confirmtext'))) confirmtext = $(ele).data('confirmtext');
    }
  }
  else if (!_.isUndefined($(ele).closest('[data-arg-action]').data('arg-action'))) {
    action = $(ele).closest('[data-arg-action]').data('arg-action');
    if(!_.isUndefined($(ele).closest('[data-arg-action]').data('confirm'))) confirm = $(ele).closest('[data-arg-action]').data('confirm');
    if(!_.isUndefined($(ele).closest('[data-arg-action]').data('confirmtitle'))) confirmtitle = $(ele).closest('[data-arg-action]').data('confirmtitle');
    if(!_.isUndefined($(ele).closest('[data-arg-action]').data('confirmtext'))) confirmtext = $(ele).closest('[data-arg-action]').data('confirmtext');
  }
  if (!_.isUndefined($(ele).data('arg-on')) && !_.isUndefined($(ele).data('arg-off'))) {
    if ($(ele).hasClass($(ele).data('class-on'))) arg = stringify({'arg': parseType($(ele).data('arg-off'), type)});
    else arg = stringify({'arg': parseType($(ele).data('arg-on'), type)});
  } else {
    if (!_.isUndefined($(ele).data('arg'))) arg = stringify({'arg':parseType($(ele).data('arg'), type)});
    else if(!_.isUndefined($(ele).data('arg-source'))) {
      if($(ele).data('arg-source') == 'this') val = parseType($(ele).val(), type);
      else val = parseType($($(ele).data('arg-source')).data('arg'), type);
      if(_.isUndefined(val)) val = {};
      if(!_.isUndefined($(ele).data('arg-sourcekey'))) {
        arg = {"arg":{}};
        arg['arg'][$(ele).data('arg-sourcekey')] = val;
        if(!_.isUndefined($(ele).data('arg-add'))) arg = $.extend(true, arg, {'arg': parseType($(ele).data('arg-add'), type)});
        arg = stringify(arg);
      } else arg = stringify({'arg':val});
    } else if ($(ele).is('input[type="checkbox"]')) {
      arg = stringify({'arg':$(ele).prop('checked')});
    } else arg = "{}";
  }
  return {'action': action, 'arg': arg, 'confirm': confirm, 'confirmtitle': confirmtitle, 'confirmtext': confirmtext};
}

var callAction = function(action, arg) {
  $.each($.isArray(action) ? action : [action], function(i, act){
    // Relative path : $.postJSON(proto+'//' + host + '/nodes/' + encodeURIComponent(node) + '/REST/actions/' + encodeURIComponent(act) + '/call', arg, function () {
    $.postJSON('REST/actions/' + encodeURIComponent(act) + '/call', arg, function () {
      console.log(act + " - Success");
    }).fail(function (e, s) {
      errtxt = s;
      if (e.responseText) errtxt = s + "\n" + e.responseText;
      console.log("exec - Error:\n" + errtxt, "error");
    });
  });
};

var fillPicker = function() {
  // fill editor file list
  var pickers = $('.nodel-editor select.picker');
  $.each(pickers, function(i,picker) {
    $(picker).empty();
    $(picker).append('<option value="" selected disabled hidden></option>');
    // Relative path : $.getJSON(proto+'//' + host + '/nodes/' + encodeURIComponent(node) + '/REST/files', function (data) {
    $.getJSON('REST/files', function (data) {
      data.sort(function(a, b){
        if (a['path'] == b['path']) return 0;
        if (a['path'] > b['path']) return 1;
        else return -1;
      });
      $.each(data, function(i, file){
        if(allowedtxt.concat(allowedbinary).indexOf(file['path'].split('.').pop()) > -1) $(picker).append('<option value="'+file['path']+'">'+file['path']+'</option>');
      });
      if((typeof $(picker).data('goto') !== 'undefined') && ($(picker).data('goto') != '')) {
        $(picker).val($(picker).data('goto'));
        $(picker).trigger('change');
        $(picker).data('goto','');
      }
    });
  });
};

var fillUIPicker = function() {
  // fill UI file list
  var pickers = $('.uipicker');
  $.each(pickers, function(i,picker) {
    var pickerlist = $(picker).find('.dropdown-menu');
    $(pickerlist).empty();
    // Relative path : $.getJSON(proto+'//' + host + '/nodes/' + encodeURIComponent(node) + '/REST/files', function (data) {
    $.getJSON('REST/files', function (data) {
      data.sort(function(a, b){
        if (a['path'] == b['path']) return 0;
        if (a['path'] > b['path']) return 1;
        else return -1;
      });
      $.each(data, function(i, file){
        if(file['path'].match(/content\/(?!index\.htm|nodes\.xml|index-sample.xml|index-sample\.xml\.htm)\w*\.(xml|html|htm)/g)) {
          $(pickerlist).append('<li><a href="'+file['path'].replace('content/','')+'">'+file['path'].replace('content/','')+'</a></li>');
        }
      });
      if($(pickerlist).find('li').length == 0) {
        $(picker).find('.dropdown-toggle').prop('disabled', 'disabled');
      } else {
        $(picker).find('.dropdown-toggle').removeAttr('disabled');
      }
    });
  });
};

// function to update the console
var updateConsoleForm = function(){
  if(typeof $('body').data('nodel-console') == 'undefined'){
    if($(".nodel-console").length) $('body').data('nodel-console', true);
  } 
  if($('body').data('nodel-console')){
    if(!_.isUndefined($('body').data('nodel-console-timer'))) clearTimeout($('body').data('nodel-console-timer'));
    if(!_.isUndefined($('body').data('nodel-console-req'))) $('body').data('nodel-console-req').abort();
    var url;

    //  Relative path :
    // if(typeof $('body').data('nodel-console-seq') === "undefined") url = proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST/console?from=-1&max=200';
    // else url = proto+'//'+host+'/nodes/'+encodeURIComponent(node)+'/REST/console?from='+$('body').data('nodel-console-seq')+'&max=9999';
    if(typeof $('body').data('nodel-console-seq') === "undefined") url = 'REST/console?from=-1&max=200';
    else url = 'REST/console?from='+$('body').data('nodel-console-seq')+'&max=9999';
    var req = $.getJSON(url, function(data) {
      if(!_.isEmpty(data)){
        data.reverse();
        if (typeof $('body').data('nodel-console-seq') === "undefined") {
          if(data[0] === undefined) $('body').data('nodel-console-seq', 0);
          else $('body').data('nodel-console-seq', data[0].seq);
        }
        var eles = $(".nodel-console");
        var seq = 0;
        $.each(eles, function (i, ele) {
          if ($(ele)[0].scrollHeight - $(ele)[0].scrollTop <= $(ele)[0].clientHeight + 1) var yesscroll = true;
          $.each(data, function(key, value) {
            seq = value.seq;
            (function(key, val, yesscroll, ele) {
              setTimeout(function() {
                var data = $.view($(ele).find('.base')).data['logs'];
                $.observable(data).insert(val);
                if(data.length > 200) $.observable(data).remove(0);
                if(yesscroll) $(ele).scrollTop($(ele)[0].scrollHeight); 
              }, 0);
            })(key, value, yesscroll, ele);
          });
        });
        $('body').data('nodel-console-seq', seq+1);
      }
    }).always(function() {
      $('body').data('nodel-console-timer', setTimeout(function() { updateConsoleForm(); }, 1000));
    });
    $('body').data('nodel-console-req', req);
  }
};

// function to update the console
var updateLogForm = function(){
  if(typeof $('body').data('nodel-serverlog') == 'undefined'){
    if($(".nodel-serverlog").length) $('body').data('nodel-serverlog', true);
  } 
  if($('body').data('nodel-serverlog')){
    if(!_.isUndefined($('body').data('nodel-serverlog-timer'))) clearTimeout($('body').data('nodel-serverlog-timer'));
    if(!_.isUndefined($('body').data('nodel-serverlog-req'))) $('body').data('nodel-serverlog-req').abort();
    var url;
    if(typeof $('body').data('nodel-serverlog-seq') === "undefined") url = proto+'//'+host+'/REST/logs?from=-1&max=200';
    else url = proto+'//'+host+'/REST/logs?from='+$('body').data('nodel-serverlog-seq')+'&max=9999';
    var req = $.getJSON(url, function(data) {
      if(!_.isEmpty(data)){
        data.reverse();
        if (typeof $('body').data('nodel-serverlog-seq') === "undefined") {
          if(data[0] === undefined) $('body').data('nodel-serverlog-seq', 0);
          else $('body').data('nodel-serverlog-seq', data[0].seq);
        }
        var eles = $(".nodel-serverlog");
        var seq = 0;
        $.each(eles, function (i, ele) {
          if ($(ele)[0].scrollHeight - $(ele)[0].scrollTop <= $(ele)[0].clientHeight + 1) var yesscroll = true;
          $.each(data, function(key, value) {
            seq = value.seq;
            var data = $.view($(ele).find('.base')).data['logs'];
            $.observable(data).insert(value);
            if(data.length > 200) $.observable(data).remove(0);
          });
          if(yesscroll) $(ele).scrollTop($(ele)[0].scrollHeight);
        });
        $('body').data('nodel-serverlog-seq', seq+1);
      }
    }).always(function() {
      $('body').data('nodel-serverlog-timer', setTimeout(function() { updateLogForm(); }, 1000));
    });
    $('body').data('nodel-serverlog-req', req);
  }
};

var filterSelected = [];
var doUpdateCharts = function (rawMeasurements) {
  var getCategoryAnd = function(measurement) {
    var parts = measurement.name.split(".");
    var category, subcategory;
    if (parts.length === 2) {
      category = parts[0];
      subcategory = parts[1];
    } else {
      category = "general";
      subcategory = measurement.name;
    }
    return [category, subcategory];
  };

  rawMeasurements.sort(function (x, y) {
    return x.name.localeCompare(y.name);
  });

  // prepare <select> element
  var filter = $(".nodel-charts-filter");
  if (!filter || filter.length < 1) {
    // append element
    $(".nodel-charts").append(
      '<div class="nodel-charts-filter">\
        <select id="charts-filter" multiple data-actions-box="true" data-width="100%" data-size="10" data-header="Select"></select>\
      </div>'
    );
    // populate
    $("#charts-filter").selectpicker();

    // add options (category only)
    var categorySet = {};
    rawMeasurements.forEach(function (measurement, i, a) {
      var parts = getCategoryAnd(measurement);
      var category = parts[0];
      
      if (!categorySet[category]) {
        categorySet[category] = category;
        $(".nodel-charts-filter select").append('<option value="' + category + '">' + category + "</option>");
      }
    });
    // add callback
    $(".nodel-charts-filter select").on("change", function (e) {
      // console.info($(this).val()); // []
      filterSelected = $(this).val();
      // immediately update measurement
      $.getJSON("/REST/diagnostics/measurements", function (rawMeasurements) {
        doUpdateCharts(rawMeasurements);
      });
    });
  }

  // draw/delete charts
  rawMeasurements.forEach(function (measurement, i, a) {
    try {
      var parts = getCategoryAnd(measurement);
      var category = parts[0];
      var subcategory = parts[1];

      var re = /[^a-zA-Z0-9]/g;
      var categoryForDiv = category.replace(re, "_");
      var subcategoryForDiv = subcategory.replace(re, "_");
      var nameForDiv = measurement.name.replace(re, "_");
      var categoryDiv = $("#" + categoryForDiv);

      // delete charts unless selected
      if (filterSelected.indexOf(category) === -1) {
        // get rid of element
        $("#" + categoryForDiv + "_wrapper").remove();
        return;
      }

      //drawChart(measurement.values, measurement.isRate, measurement.name);
      var scale = measurement.isRate ? 10 : 1;
      var chartData = new google.visualization.DataTable();
      chartData.addColumn("string", measurement.name);
      chartData.addColumn("number", measurement.name);
      measurement.values.forEach(function (element, index, array) {
        chartData.addRow(["", element / scale]);
      });

      if (categoryDiv.length === 0) {
        $(".nodel-charts").append('<div id="' + categoryForDiv + "_wrapper" + '"><h6>' + category + '</h6><hr/><div class="col-sm-12"><div class="row" id="' + categoryForDiv + '"></div></div></div>');
        categoryDiv = $("#" + categoryForDiv);
      }
      var chartDiv = $("#" + nameForDiv);
      var chart;
      if (chartDiv.length === 0) {
        // console.log('Preparing new ' + nameForDiv);
        chartDiv = categoryDiv.append(
          '<div id="' + nameForDiv + '" class="col-sm-4 chart-min"></div>'
        );
        chart = {
          chart: new google.visualization.LineChart(document.getElementById(nameForDiv)),
          options: {
            title: subcategory,
            vAxis: {
              minValue: 0,
            },
            legend: {
              position: "none",
            },
          },
        };
        var prepared = {};
        prepared[measurement.name] = chart;
        $.extend($("body").data("nodel-charts-prepared"), prepared);
      } else {
        chart = $("body").data("nodel-charts-prepared")[measurement.name];
      }
      chart.chart.draw(chartData, chart.options);
    } catch (err) {
      throw "draw chart failed related to " + measurement.name + ": " + err;
    }
  });
};

var updateCharts = function () {
  if (typeof $("body").data("nodel-charts") == "undefined") {
    if ($(".nodel-charts").length) {
      $("body").data("nodel-charts", false);
      googleCharts.GoogleCharts.load(updateCharts);
    }
  } else if (!$("body").data("nodel-charts") && google) {
    google.setOnLoadCallback(updateCharts);
    $("body").data("nodel-charts", true);
    $("body").data("nodel-charts-prepared", {});
  } else if ($("body").data("nodel-charts")) {
    $.getJSON("/REST/diagnostics/measurements", function (rawMeasurements) {
      doUpdateCharts(rawMeasurements);
    }).always(function () {
      $("body").data("nodel-charts-timer", setTimeout(function() { updateCharts(); }, 10000));
    });
  }
};

var populateAuxComponents = function () {
  // Note : Please use with dashboard only.(not properly work with recipes)
  // spectrum color picker
  $('.spectrum-color-picker').each(function () {

    // check the type of color format given
    var format = $(this).data('options');
    if (!format) {
      format = 'rgb';
    }

    $(this).spectrum({
      type: 'text',
      theme: 'sp-dark',
      showPalette: true,
      showAlpha: false,
      allowEmpty: false,
      preferredFormat: "rgb",
      showInput: true,
      showButtons: false,
      formatWithChannels: format
    });

    $(this).on('move.spectrum', function (e, colorSpaceString) {
      var ele = $(this);
      data = getAction(this);
      if (!_.isFunction($(this).data('throttle'))) {
        $(ele).data('throttle', _.throttle(function (act, ar) {
          callAction(act, ar);
        }, 250));
      }
      $(ele).data('throttle')(
        data.action,
        stringify({'arg': colorSpaceString})
      );
    });
  });

  // QR code
  $('.qrcode-card').each(function() {
    var qrcodeDiv = $(this).find('.qrcode')
    var qrcodeHelpDiv = $(this).find('.qrcode-help')
    var eventString = $(qrcodeDiv).data('event');
    var textString = $(qrcodeDiv).data('text');

    // put 'place holder' if text is empty.
    if (!textString || textString.length < 1) {
      textString = ''; // white square
    }

    var height = $(qrcodeDiv).data('height');
    height = (parseInt(height) || 128);

    var qrcodeInstance = $(qrcodeDiv).data('qrcode');
    if (!qrcodeInstance) {
      qrcodeInstance = new QRCode(qrcodeDiv[0], {
        text: textString,
        width: height,
        height: height,
        colorDark : "#000000",
        colorLight : "#ffffff",
        correctLevel : QRCode.CorrectLevel.H
      });
      // adjust width
      $(qrcodeDiv).css('width', height + 4); // plus padding
      if (qrcodeHelpDiv.length > 0) {
        $(qrcodeHelpDiv).css('width', height + 4); // plus padding
      }
      $(qrcodeDiv).data('qrcode', qrcodeInstance);
    } else {
      qrcodeInstance.clear();
      qrcodeInstance.makeCode(textString);
    }
  });
};

var updateLogs = function(){
  if(!("WebSocket" in window) || ($('body').data('trypoll'))){
    var url;
    // Relative path :
    // if (typeof $('body').data('seq') === "undefined") url = proto+'//' + host + '/nodes/' + encodeURIComponent(node) + '/REST/activity?from=-1';
    // else url = proto+'//' + host + '/nodes/' + encodeURIComponent(node) + '/REST/activity?from=' + $('body').data('seq');
    if (typeof $('body').data('seq') === "undefined") url = 'REST/activity?from=-1';
    else url = 'REST/activity?from=' + $('body').data('seq');
    $.getJSON(url, function (data) {
      online();
      if (typeof $('body').data('seq') === "undefined") {
        var noanimate = true;
        $('body').data('seq', -1);
        // get length minus duplicates
        var len = data.filter(function (data, index, self) {
          return index === self.findIndex(function (t) {
            return data.seq !== 0 && t.source === data.source && t.type === data.type && t.alias === data.alias;
          });
        }).length;
        var eles = $(".nodel-log");
        $.each(eles, function (i, ele) {
          var src = $.view($(ele).find('.base')).data;
          $.observable(src).setProperty('total', len);
        });
        if(len == 0) init_log();
      }
      data.sort(function (a, b) {
        return a.seq < b.seq ? -1 : a.seq > b.seq ? 1 : 0;
      });
      $.each(data, function (key, value) {
        if(value.seq != 0) {
          $('body').data('seq', value.seq + 1);
          throttleLog(value, noanimate);
        }
      });
    }).fail(function() {
      offline();
    }).always(function () {
      $('body').data('update', setTimeout(function() { updateLogs(); }, 1000));
    });
  } else {
    // Relative path : $.getJSON(proto+'//'+host+'/nodes/' + encodeURIComponent(node) + '/REST/', function(data){
    $.getJSON('REST/', function(data){
      var wsproto = 'ws:';
      if (proto == 'https:') wsproto = 'wss:';

      // Websocket server is unified with http server.
      // So we don't need to use data['webSocketPort'].
      var wsPort = window.document.location.port;
      var wshost = wsproto+"//"+document.location.hostname+":"+wsPort+"/nodes/"+node;
      try{
        var socket = new WebSocket(wshost);
        socket.onopen = function(){
          console.log('Socket Status: '+socket.readyState+' (open)');
          online(socket);
        }
        socket.onmessage = function(msg){
          var data = JSON.parse(msg.data);
          //console.log('Received:');
          //console.log(data);
          if('activityHistory' in data){
            data['activityHistory'].sort(function (a, b) {
              return a.seq < b.seq ? -1 : a.seq > b.seq ? 1 : 0;
            });
            // get data minus duplicates
            var datafil = data['activityHistory'].filter(function (data, index, self) {
              return index === self.findIndex(function (t) {
                return data.seq !== 0 && t.source === data.source && t.type === data.type && t.alias === data.alias;
              });
            });
            var len = datafil.length;
            var eles = $(".nodel-log");
            $.each(eles, function (i, ele) {
              var src = $.view($(ele).find('.base')).data;
              $.observable(src).setProperty('total', len);
            });
            // TODO: disable auto log if > 1000 entries
            if(len > 0) {
              $.each(datafil, function(i) {
                throttleLog(this, true);
              });
            } else init_log();
          } else throttleLog(data['activity']);
        }
        socket.onclose = function(){
          console.log('Socket Status: '+socket.readyState+' (Closed)');
          offline();
          $('body').data('update', setTimeout(function() { updateLogs(); }, 1000));
        }
        // proactively disconnect websocket when the page is not being viewed
        $(document).off("visibilitychange.socket").on("visibilitychange.socket", function() {
          if(document.hidden) socket.close();
          else updateLogs();
        });
        // proactively disconnect when network is disconnected
        $(window).off("offline.socket").on("offline.socket", function() {
          socket.close();
        });
        $(window).off("online.socket").on("online.socket", function() {
          if(!document.hidden) updateLogs();
        });
      } catch(exception){
        console.log('Error: '+exception);
        offline();
        $('body').data('update', setTimeout(function() { updateLogs(); }, 1000));
      }
    }).fail(function(){
      console.log('Error reading configuration (getJSON failed)');
      offline();
      $('body').data('update', setTimeout(function() { updateLogs(); }, 1000));
    });
  }
};

var checkHostOnline = function() {
  var url = proto+'//' + host + '/REST/logs?from=0&max=1';
  $.getJSON(url, function (data) {
    online();
  }).fail(function() {
    offline();
  }).always(function () {
    $('body').data('checkonline', setTimeout(function() { checkHostOnline(); }, 1000));
  });
};

var online = function(socket){
  if(socket) $('body').data('timeout', setInterval(function() { socket.send('{}'); }, 1000));
  if(_.isUndefined($('body').data('trypoll'))) {
    $('body').data('trypoll', false);
  };
  $('#offline').modal('hide');
};

var offline = function(){
  clearInterval($('body').data('timeout'));
  if(_.isUndefined($('body').data('trypoll'))) {
    $('body').data('trypoll', true);
    alert('Websockets unavailable, trying polling mode');
  } else {
    $('.modal').modal('hide');
    $('#offline').modal('show');
  }
};

throttleLogProcess = _.throttle(function(ani) {
  for (var i in throttle['logs']) {
    if(throttle['logs'][i]['unprocessed']) {
      throttle['logs'][i]['unprocessed'] = false;
      parseLog(throttle['logs'][i], ani);
    }
  }
}, 100);

var throttleLog = function(log, ani){
  log.unprocessed = true;
  log.id = log.source + '_' + log.type + '_' + log.alias;
  log.ani = ani;
  if(typeof throttle['logs'][log.id] !== 'undefined' && _.isMatch(log.arg, throttle['logs'][log.id]['arg'])) log.changed = false;
  else log.changed = true;
  throttle['logs'][log.id] = log;
  if(!document.hidden) throttleLogProcess(ani);
};

var process_showevent = function(log){
  var eles = $(".nodel-showevent").filter(function() {
    return $.inArray(log.alias, $.isArray($(this).data('showevent')) ? $(this).data('showevent') : [$(this).data('showevent')]) >= 0;
  });
  $.each(eles, function (i, ele) {
    if ($(ele).hasClass('sect')) {
      if($(this).data('showeventarg')){
        var larg = _.get(log.arg, $(this).data('showeventarg'), null);
      } else larg = log.arg;
      switch ($.type(larg)) {
        case "string":
        case "number":
          $(ele).hide();
          $(ele).filter(function() {
            return $.inArray(larg, $.isArray($(this).data('showarg')) ? $(this).data('showarg') : [$(this).data('showarg')]) >= 0;
          }).show();
          break;
        case "boolean":
          $(ele).hide();
          if(_.isUndefined($(ele).data('showeventdata'))) $(ele).data('showeventdata', {});
          var val = $(ele).data('showeventdata');
          val[log.alias] = larg;
          $(ele).data('showeventdata', val);
          $.each($(ele).data('showeventdata'), function(i, e){
            if(e == true) $(ele).show();
          });
          // fix scroll for hidden console
          $(ele).find('.nodel-console').scrollTop(999999);
          break;
      };
    }
  });
  if(eles.length) updatepadding();
}

var process_event = function(log){
  var eles = $(".nodel-event").filter(function() {
    return $.inArray(log.alias, $.isArray($(this).data('event')) ? $(this).data('event') : [$(this).data('event')]) >= 0;
  });
  $.each(eles, function (i, ele) {
    if($(ele).hasClass('dynamic')) {
      $(ele).data('dynamic',log);
    }
    switch ($.type(log.arg)) {
      case "number":
        if ($(ele).not('.meter, .signal, .button-group').is("div")) {
          $(ele).children().filter(function () {
            return $(this).attr("data-arg") > log.arg;
          }).removeClass('btn-success').addClass('btn-default');
          $(ele).children().filter(function () {
            return $(this).attr("data-arg") <= log.arg;
          }).removeClass('btn-default').addClass('btn-success');
        } else if ($(ele).hasClass("meter")) {
          updatemeter(ele, log.arg);
        } else if ($(ele).hasClass("signal")) {
          updatesignal(ele, log.arg);
        } else if ($(ele).is("input")) {
          $(ele).not('.active').val(log.arg);
        } else if ($(ele).hasClass('toint')) {
          $(ele).text(parseInt(log.arg));
        } else if ($(ele).hasClass('btn')) {
          $(ele).removeClass($(ele).data('class-on'));
          $(ele).filter(function() {
            return $.inArray(log.arg, $.isArray($(this).data('arg')) ? $(this).data('arg') : [$(this).data('arg')]) >= 0;
          }).addClass($(ele).data('class-on'));
        } else if ($(ele).hasClass('button-group')) {
          $(ele).find('.btn-of-groups').removeClass('btn-success').addClass('btn-default');
          $(ele).find('.btn-of-groups').filter(function() {
            return $.inArray(log.arg, $.isArray($(this).data('arg')) ? $(this).data('arg') : [$(this).data('arg')]) >= 0;
          }).removeClass('btn-default').addClass('btn-success');
        } else {
          if ($(ele).is("output, span, h4, p")) $(ele).text(log.arg);
          // lists
          $(ele).children('li').has('a[data-arg]').removeClass('active');
          $(ele).children('li').has('a[data-arg="' + log.arg + '"]').addClass('active');
          // button select
          $(ele).parents('.btn-select').children('button').children('span:first-child').text($(ele).children('li').has('a[data-arg="' + log.arg + '"]').text());
          // pages
          $("[data-page]").hide();
          $('[data-page="' + log.arg + '"]').show();
        }
        break;
      case "string":
        if($(ele).hasClass('btn-pswitch')){
          var arg = log.arg.toLowerCase().replace(/[^a-z]+/gi, "");
          switch (arg) {
            case "on":
              $(ele).children('[data-arg="On"]').addClass($(ele).data('class-on')).removeClass('btn-default').removeClass('btn-warning');
              $(ele).children('[data-arg="Off"]').addClass('btn-default').removeClass($(ele).data('class-off')).removeClass('btn-warning');
              break
            case "off":
              $(ele).children('[data-arg="Off"]').addClass($(ele).data('class-off')).removeClass('btn-default').removeClass('btn-warning');
              $(ele).children('[data-arg="On"]').addClass('btn-default').removeClass($(ele).data('class-on')).removeClass('btn-warning');
              break;
            case "partiallyon":
              $(ele).children('[data-arg="On"]').addClass('btn-warning').removeClass('btn-default').removeClass($(ele).data('class-on'));
              $(ele).children('[data-arg="Off"]').addClass('btn-default').removeClass($(ele).data('class-off')).removeClass('btn-warning');
              break
            case "partiallyoff":
              $(ele).children('[data-arg="Off"]').addClass('btn-warning').removeClass('btn-default').removeClass($(ele).data('class-off'));
              $(ele).children('[data-arg="On"]').addClass('btn-default').removeClass($(ele).data('class-on')).removeClass('btn-warning');
              break;
          }
        } else if ($(ele).hasClass('label-pbadge')) {
          var arg = log.arg.toLowerCase().replace(/[^a-z]+/gi, "");
          switch (arg) {
            case "on":
              $(ele).text($(ele).data('on'));
              $(ele).addClass($(ele).data('class-on')).removeClass('label-default').removeClass('label-warning').removeClass($(ele).data('class-off'));
              break;
            case "off":
              $(ele).text($(ele).data('off'));
              $(ele).addClass($(ele).data('class-off')).removeClass('label-default').removeClass('label-warning').removeClass($(ele).data('class-on'));
              break;
            case "partiallyon":
              $(ele).text($(ele).data('on'));
              $(ele).addClass('label-warning').removeClass('label-default').removeClass($(ele).data('class-on')).removeClass($(ele).data('class-off'));
              break;
            case "partiallyoff":
              $(ele).text($(ele).data('off'))
              $(ele).addClass('label-warning').removeClass('label-default').removeClass($(ele).data('class-on')).removeClass($(ele).data('class-off'));
              break;
          }
        } else if ($(ele).hasClass('scrollbar-inner')) {
          var arg = converter.makeHtml(log.arg);
          $(ele).html(arg);
        } else if ($(ele).hasClass('btn')) {
          $(ele).removeClass($(ele).data('class-on'));
          $(ele).filter(function() {
            return $.inArray(log.arg, $.isArray($(this).data('arg')) ? $(this).data('arg') : [$(this).data('arg')]) >= 0;
          }).addClass($(ele).data('class-on'));
        } else if ($(ele).hasClass('button-group')) {
          $(ele).find('.btn-of-groups').removeClass('btn-success').addClass('btn-default');
          $(ele).find('.btn-of-groups').filter(function() {
            return $.inArray(log.arg, $.isArray($(this).data('arg')) ? $(this).data('arg') : [$(this).data('arg')]) >= 0;
          }).removeClass('btn-default').addClass('btn-success');
        } else if ($(ele).hasClass('spectrum-color-picker')) {
          $(ele).spectrum('setWithChannels', log.arg); // can not use val(colorString) with spectrum color picker.
        } else if ($(ele).hasClass('qrcode')) {
          var qrcodeInstance = $(ele).data('qrcode');
          if (qrcodeInstance) {
            qrcodeInstance.clear();
            qrcodeInstance.makeCode(log.arg); // can not use val() with QRCode.
          }
        } else {
          if ($(ele).is("span, h4, p")) $(ele).text(log.arg);
          // lists
          $(ele).children('li').has('a[data-arg]').removeClass('active');
          $(ele).children('li').has('a[data-arg="' + log.arg + '"]').addClass('active');
          // button select
          $(ele).parents('.btn-select').children('button').children('span:first-child').text($(ele).children('li').has('a[data-arg="' + log.arg + '"]').text());
          // pages
          $("[data-page]").hide();
          $('[data-page="' + log.arg + '"]').show();
          if($(ele).is("input")) $(ele).not(':active').val(log.arg);
          // image
          if ($(ele).is("img")) $(ele).attr("src", log.arg);
        }
        break;
      case "boolean":
        if($(ele).hasClass('btn-switch')) {
          if (log.arg) {
            $(ele).children('[data-arg=true]').addClass($(ele).data('class-on')).removeClass('btn-default');
            $(ele).children('[data-arg=false]').addClass('btn-default').removeClass($(ele).data('class-off'));
          } else {
            $(ele).children('[data-arg=false]').addClass($(ele).data('class-off')).removeClass('btn-default');
            $(ele).children('[data-arg=true]').addClass('btn-default').removeClass($(ele).data('class-on'));                  
          }
        } else if($(ele).is("a.btn")) {
          if (log.arg) $(ele).addClass($(ele).data('class-on')).removeClass('btn-default');
          else $(ele).addClass('btn-default').removeClass($(ele).data('class-on'));
        } else if($(ele).is("input[type='checkbox'")) {
          $(ele).prop('checked',log.arg);
        } else $(ele).val(log.arg);
        break;
      case "undefined":
        if($(ele).is("span, h4, p, output")) $(ele).text('');
        else if($(ele).is("input")) $(ele).not(':active').val('');
        break;
    }
  });
}

var process_status = function(log) {
  var eles = $(".nodel-status").filter(function() {
    return $.inArray(log.alias, $.isArray($(this).data('status')) ? $(this).data('status') : [$(this).data('status')]) >= 0;
  });
  $.each(eles, function (i, ele) {
    var ele = $(ele);
    var clstype = ele.hasClass('panel') ? 'panel' : 'label';
    if(!_.isUndefined(log.arg) && !_.isUndefined(log.arg['level']) && _.isNumber(log.arg['level'])){
      var msg = '';
      if(!_.isUndefined(log.arg['message']) && _.isString(log.arg['message'])) msg = log.arg['message'];
      ele.find('.status').not('[data-status]').text(msg);
      if(ele.hasClass('status')) ele.text(msg);
      switch(log.arg['level']) {
        case 0:
          ele.removeClass(clstype+'-default '+clstype+'-warning '+clstype+'-danger '+clstype+'-primary').addClass(clstype+'-success');
          break;
        case 1:
          ele.removeClass(clstype+'-default '+clstype+'-success '+clstype+'-danger '+clstype+'-primary').addClass(clstype+'-warning');
          break;
        case 2:
        case 3:
        case 4:
          ele.removeClass(clstype+'-default '+clstype+'-success '+clstype+'-warning '+clstype+'-primary').addClass(clstype+'-danger');
          break;
        case 5:
          ele.removeClass(clstype+'-default '+clstype+'-success '+clstype+'-warning '+clstype+'-danger').addClass(clstype+'-primary');
          break;
      }
    } else if(_.isBoolean(log.arg)) {
      if (log.arg) $(ele).addClass(clstype+'-success').removeClass(clstype+'-default');
      else $(ele).addClass(clstype+'-default').removeClass(clstype+'-success');
    }
  });
}

var process_render = function(log){
  var eles = $(".nodel-render").filter(function() {
    return $.inArray(log.alias, $.isArray($(this).data('render')) ? $(this).data('render') : [$(this).data('render')]) >= 0;
  });
  $.each(eles, function (i, ele) {
    if($(ele).data('render-template')) {
      try {
        $(ele).html($($(ele).data('render-template')).render(log));
        if(!_.isUndefined($(ele).data('dynamic'))) parseLog($(ele).data('dynamic'));
      } catch(err) {
        console.log(err.message);
      } finally {
        return true;
      }
    }
  });
}

var process_form = function(log){
  var eles = $(".nodel-schema-"+log.type).filter(function() {
    return $.inArray(log.alias, $.isArray($(this).data('name')) ? $(this).data('name') : [$(this).data('name')]) >= 0;
  });
  $.each(eles, function (i, ele) {
    setProps($.view($(ele).find('.base')).data, {'arg':log.arg});
    refreshCronFeedback(ele);
    if(!log.ani) {
      var col = log.type == 'action' ? colours['success'] : colours['danger'];
      var def = colours['default'];
      $(ele).find('button[type="submit"] > span').stop(true, true).css({'color': col}).animate({'color': def}, 1000);
    };
  });
}

var process_log = function(log, idx){
  var eles = $(".nodel-log");
  var alias = encodr(log.alias);
  $.each(eles, function (i, ele) {
    var src = $.view($(ele).find('.base')).data;
    var data = src['logs'];
    var srcid = log.source + '_' + log.type + '_' + log.alias;
    var ind = -1;
    for (var i = 0; i < data.length; i++) {
      if (srcid === data[i].id) {
        ind = i;
        break;
      }
    }
    if(ind > -1) {
      $.observable(data[ind]).setProperty({'arg': log.arg, 'timestamp': log.timestamp, 'seq': log.seq});
      if(!src.hold && !log.ani) $.observable(data).move(ind, 0);
    } else {
      var entry = {
        'id':log.source+'_'+log.type+'_'+log.alias,
        'alias':alias,
        'rawalias':log.alias,
        'type':log.type,
        'source':log.source,
        'arg':log.arg,
        'timestamp': log.timestamp,
        'seq': log.seq
      };
      $.observable(data).insert(0, entry);
    }
    // animate icon
    if(!log.ani) {
      $(ele).find('.log_'+log.source+'_'+log.type+'_'+alias+ ' .logicon').stop(true,true).css({'opacity': 1}).animate({'opacity': 0.2}, 1000);
    }
    if((data.length >= src.total) && src.init == true) {
      if(src.total > 100)  $.observable(src).setProperty('hold', true);
      $.observable(src).setProperty('init', false);
    }
  });
}

var init_log = function(){
  var eles = $(".nodel-log");
  $.each(eles, function (i, ele) {
    var src = $.view($(ele).find('.base')).data;
    $.observable(src).setProperty('init', false);
  });
}

var parseLog = function(log){
  if(log.type=='event' && log.source=='local'){
    switch(log.alias) {
      case "Title":
        $('#title, title').text(log.arg)
        console.log(log.arg);
        break;
      case "Clock":
        var time = moment(log.arg).utcOffset(log.arg);
        $('#clock').data('time',time).text(time.format('h:mm:ss a'));
        break;
      default:
        // handle show-hide events
        requestAnimationFrame(function() {
          process_showevent(log);
        });
        // handle event data updates
        requestAnimationFrame(function() {
          process_event(log);
        });
        // handle status update
        requestAnimationFrame(function() {
          process_status(log);
        });
        // handel dynamic templates
        requestAnimationFrame(function() {
          process_render(log);
        });
    }
  }
  if(log.source=='local'){
    // nodel forms
    requestAnimationFrame(function() {
      process_form(log);
    });
  }
  // process binding events
  if(log.source=='remote'){
    if(log.type == "eventBinding"){
      var eles = $(".nodel-remote");
      var alias = encodr(log.alias);
      $.each(eles, function(i, ele) {
        var data = $.view($(ele).find('.base')).data;
        $.observable(data.events[alias]).setProperty('_$status', log.arg);
      });
    } else if(log.type == "actionBinding"){
      var eles = $(".nodel-remote");
      var alias = encodr(log.alias);
      $.each(eles, function(i, ele) {
        var data = $.view($(ele).find('.base')).data;
        $.observable(data.actions[alias]).setProperty('_$status', log.arg);
      });
    }
  }
  // nodel log
  requestAnimationFrame(function() {
    process_log(log);
  });
};

var getNodeName = function() {
  var d = $.Deferred();
  var pathParts = window.location.pathname.split( '/' );
  var nodesIndex = pathParts.indexOf('nodes');
  var nodeName = (nodesIndex >= 0 ? pathParts[nodesIndex + 1] : null);
  if (nodeName && nodeName.length > 0) {
    node = decodeURIComponent(nodeName.replace(/\+/g, '%20'));
    setTimeout(function() {
      d.resolve();
      }, 50
    );
  }else {
    $.getJSON('REST', function(data) { // Relative path
      if (data['name']) {
        node = getVerySimpleName(data['name']);
      }
    }).always(function() {
      d.resolve();
    });
  }
  return d.promise();
};
