<div align="center">

  <img src="http://nodel.io/media/1066/logo-nodel.png" alt="Nodel logo" height="110">

  <p>
    <a href="http://www.mozilla.org/MPL/2.0">
      <img src="https://img.shields.io/badge/license-MPL%202.0-brightgreen.svg" alt="License: MPL 2.0">
    </a>
    <a href="https://github.com/museumsvictoria/nodel/releases">
      <img src="https://img.shields.io/github/v/release/museumsvictoria/nodel.svg" alt="Latest release">
    </a>
    <a href="https://github.com/museumsvictoria/nodel/releases">
      <img src="https://img.shields.io/github/downloads/museumsvictoria/nodel/total?logo=github" alt="Total downloads">
    </a>
    <img src="https://img.shields.io/badge/Java-11%2B-orange.svg" alt="Requires Java 11+">
  </p>

</div>


Nodel is an open source digital media control system for museums and galleries.

It uses a series of nodes that perform **"actions"** or respond to **"signals"** to control various devices on a network, allowing quick and easy management of digital media devices.

Nodel is typically used to control digital media in galleries, museums, corporate meeting rooms and digital signage.

In short, Nodel can manage any programmable device across a wide range of platforms.

###### Why Nodel?

* It is simple to deploy, operate and maintain
* It runs on any operating system
* It runs on any browser including mobile devices
* Best of all, it is open source and free

-------------
![activityroomexample](http://nodel.io/media/1065/activityroomnodel_cut.png)

About
============

Nodel is comprised of two parts - the platform and the recipes.

### Platform 

The **platform** or core system is written in Java and is the communication layer that allows nodes to interact with each other.

###### Why Java?

* It is one of the most portable and ubiquitous managed execution environments in the industry, running 3 billion devices worldwide
* It allows large numbers of nodes to be efficiently hosted with the smallest footprint
* It is a very mature and robust ecosystem

An active instance of the platform (aka. "nodehost") can manage any number of integrated media devices, or assistant tools (schedulers, monitors, groups) to form a coherent and manageable network of *nodes*.

These nodes are discoverable from other nodehosts on the same network, by which a series of user specified *bindings* allows the seamless propagation of remote actions and signals between a group of nodes.

### Recipes

**Recipes** are scripted in Python and are programmed to perform tasks, which might involve switching on a projector or playing a certain audio or video clip.

###### Why Python?

* It is equally ubiquitous in the industry with readily accessible documentation, libraries and source code
* It excels as a scripting environment both for heavy and lightweight tasks
* Short, succinct and neat code makes scripting a breeze

There are example available on the [recipes](https://github.com/museumsvictoria/nodel-recipes) repository.

The simple high-level nature of the Nodel protocol means aternative languages and environments can easily participate in the Nodel network as long as they come with a minimal set of networking functions.

###### Jython 2.7 migration notes

The embedded Python runtime is Jython 2.7 (previously 2.5). Recipes written for 2.5 should work unchanged, as Nodel keeps the behaviour they rely on, such as `None` for a missing parameter and byte literals like `'\xaa'` matching device data. The differences left are rare:

* `raise 'text'` raises a `TypeError`. Use `raise Exception('text')`.
* Passing arguments to a new-style class that has no `__init__` raises a `TypeError`, and repeating a keyword argument in a call is a syntax error.
* Malformed XML raises `ElementTree.ParseError` instead of `ExpatError`.
* A Java list or set now equals a Python one with the same items. On 2.5 they were never equal.
* `file()` and values set in `os.environ` need `unicode` for accents, e.g. `file(u'café.txt')`. `open()` takes either.
* On a `str`, `upper()`, `lower()` and `isalpha()` only know ASCII letters. On `unicode`, `strip()` and `split()` also treat `\xa0` and `\x85` as spaces.
* `strptime()` raises a `ValueError` for a leading space or a value out of range, e.g. `25:70`, instead of adjusting it.
* `str()` of a `float` from 1e11 up to 1e12 gives `1e+11` instead of `100000000000.0`. Use `'%.0f' % value`.

`except X, e` still works, and so does `except X as e`. Prefer the second form, as Python 3 only accepts that one.

### Nodes

A node is a self-managed, self-announcing, self-describing member of the subscription-based event-network. It's generated when a recipe sits inside the `/nodes/node_name` folder of a nodehost.

![5b4c17b046eae](https://i.loli.net/2018/07/16/5b4c17b046eae.png)

A node might represent and manage:

* A physical device
* A virtual software component on the network
* Sub-components

Each node features:

* A simple high-level addressing scheme
* A simple messaging protocol using short, well defined, human-friendly message “packets”
* A means to fully query its behaviour points – i.e. actions and signals
* Automatic management of connections between nodes
* A native TCP terminal-like interface for simple low-latency programmatic control
* An HTTP/HTML interface for high-level as well as simple programmatic control

Nodes communicate with each other using a simple, open, language independent, text-based, human readable protocol written in JSON (JavaScript Object Notation) using the principles of REST (REpresentational State Transfer). Being text-based and human readable, commonly available tools such as Telnet and Notepad can be used to test and diagnose problems on a given network.


Specifications
============

A node can run on any hardware which runs the Java Virtual Machine, which includes OS X, Windows and Linux based devices. As such, no proprietary hardware is required to install and run the system. This requires no complex and expensive infrastructure or servers to operate and allows a wide range of devices such as the cost-effective Raspberry Pi to be used in a control system design.

The platform-independent nature of Nodel also allows it to easily scale to suit your environment. Your organisation is not limited in the choice of hardware or software and the simplicity of the Nodel architecture makes it the ideal choice as a control system.

System requirements
============

* Any operating system capable of hosting the Java Runtime Environment (Java 11+) – including OS X, Windows or Linux 
* A current web browser
* Made for mobile

Quick start
===========
![5b4c2e9005ffc](https://i.loli.net/2018/07/16/5b4c2e9005ffc.gif)
* **download a [release](https://github.com/museumsvictoria/nodel/releases)**
* open a console
* `java -jar nodel.jar`
* drop some [recipes](https://github.com/museumsvictoria/nodel-recipes) into `nodes` folder
* check http://localhost:8085

Building and releases
=====================
* Latest releases can be found in [github releases](https://github.com/museumsvictoria/nodel/releases)
* Can be easily built from scratch using these [instructions](BUILDING.md)

Notes
=====
* minimum required Java version is Java 11 (available from [AdoptOpenJDK](https://adoptopenjdk.net/))
* also runs fine on Java 21 LTS despite console warnings
* for service / daemon use, see [wiki pages](https://github.com/museumsvictoria/nodel/wiki)
* check `bootstrap` files for startup config


Credits
=======

Nodel is a joint venture established between [Museums Victoria](http://museumsvictoria.com.au) and [Automatic](http://automatic.com.au). It was imagined as a replacement for Museum Victoria’s gallery control system at the time.

You may find out more about the Nodel project on the [White Paper](https://raw.githubusercontent.com/museumsvictoria/nodel/gh-pages/docs/White_Paper-Nodel.pdf).
