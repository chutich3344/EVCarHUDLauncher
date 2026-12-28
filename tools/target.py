import re, sys, xml.etree.ElementTree as ET
nodes=list(ET.parse("screen.xml").iter("node"))
key=sys.argv[1]
for n in nodes:
    rid=n.get("resource-id","").split("/")[-1]
    if key=="modes" and rid=="pillMenuContainer":
        n=list(n)[1]
    elif key!=rid and key not in n.get("text",""):
        continue
    x,y,u,v=map(int,re.findall(r"\d+", n.attrib["bounds"]))
    print((x+u)//2,(y+v)//2)
    break
else:
    sys.exit("Missing control "+key)
