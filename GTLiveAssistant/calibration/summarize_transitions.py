#!/usr/bin/env python3
"""Summarize *manually audited* one-action Growtopia transitions.
Never turn consecutive OCR snapshots into assumed moves. The input file
must be reviewed against an actual recording. No external dependencies.
Training/holdout split is by patient case, never by individual transition.
Outputs observational estimates, not hidden server constants."""
import argparse
import csv
import hashlib
import json
import math
import statistics
from collections import Counter, defaultdict

PULSE = {"extremely weak", "weak", "steady", "strong"}
TOOLS = {"Defibrillator","Sponge","Anesthetic","Stitches","Scalpel","Ultrasound","Antiseptic","Fix it","Lab Kit","Antibiotics","Transfusion","Splint","Pins","Clamp","Love Mallet"}

def split(case):
    return "holdout" if int(hashlib.sha256(case.encode()).hexdigest()[:8],16)%5==0 else "fit"

def interval(k,n):
    if not n: return None
    p=k/n; z=1.96; d=1+z*z/n
    a=(p+z*z/(2*n))/d
    b=z*math.sqrt(p*(1-p)/n+z*z/(4*n*n))/d
    return [max(0,a-b),min(1,a+b)]

def summarize(rows):
    rates=defaultdict(Counter)
    heat=defaultdict(list)
    pulse=defaultdict(Counter)
    violations=Counter()
    for r in rows:
        action=r["action"]
        result=r["outcome"]
        context=(r["diagnosis"],r["modifier"],action,r["before_visibility"],r["skill_profile"])
        if result in {"success","skill_fail"}:
            rates[context][result]+=1
        try:
            before=float(r["before_temp_f"]);after=float(r["after_temp_f"])
            if 90<=before<=115 and 90<=after<=115:
                heat[context+(result,r["before_site"],r["before_bleeding"],r["before_fever_trend"],r["event"])].append(after-before)
        except (TypeError,ValueError): pass
        if r["before_pulse"] in PULSE and r["after_pulse"] in PULSE:
            pulse[context+(result,r["before_pulse"],r["before_bleeding"],r["event"])][r["after_pulse"]]+=1
        if result=="success" and not r["event"]:
            try:
                n=int(r["before_incisions"]);nn=int(r["after_incisions"])
                if action=="Stitches" and n==1 and (nn!=0 or r["after_bleeding"] not in {"none","not reported",""}):
                    violations["last-incision closure mismatch"]+=1
                if action=="Clamp" and n!=nn: violations["clamp altered incisions"]+=1
                if action=="Pins":
                    b=int(r["before_broken"]);bb=int(r["after_broken"])
                    s=int(r["before_shattered"]);ss=int(r["after_shattered"])
                    if bb!=b+1 or ss!=s-1:violations["pin conversion mismatch"]+=1
            except (TypeError,ValueError):pass
    def stats(xs):
        return {"n":len(xs),"mean":statistics.mean(xs),"min":min(xs),"max":max(xs),"median":statistics.median(xs)}
    return {
        "count":len(rows),
        "failure_groups":[{"context":k,"n":sum(v.values()),"failures":v["skill_fail"],"wilson_95":interval(v["skill_fail"],sum(v.values()))} for k,v in sorted(rates.items())],
        "net_temperature_change":[{"context":k,**stats(v)} for k,v in sorted(heat.items())],
        "observed_pulse_transition_counts":[{"context":k,"counts":dict(v)} for k,v in sorted(pulse.items())],
        "possible_rule_mismatches_for_review":dict(violations),
    }

def main():
    p=argparse.ArgumentParser()
    p.add_argument("audited_csv")
    args=p.parse_args()
    rows={"fit":[],"holdout":[]};rejected=0;seen=set()
    with open(args.audited_csv,newline="",encoding="utf-8-sig") as f:
        for r in csv.DictReader(f):
            key=(r["case_id"],r["turn"])
            if r["verified"].lower()!="yes" or not r["case_id"] or not r["turn"] or r["action"] not in TOOLS or key in seen:
                rejected+=1;continue
            seen.add(key);rows[split(r["case_id"])].append(r)
    print(json.dumps({"warning":"Net changes and category probabilities are not latent blood/visibility values. Sparse groups are not calibrated; check rule mismatches against recordings.","rejected":rejected,"distinct_cases":{k:len({r["case_id"] for r in v}) for k,v in rows.items()},"fit":summarize(rows["fit"]),"holdout":summarize(rows["holdout"])},indent=2))
if __name__=="__main__":main()
