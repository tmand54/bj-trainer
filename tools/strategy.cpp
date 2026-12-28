#include <bits/stdc++.h>
using namespace std; typedef array<int,11> C; // 1=A..10
bool H17; int tot(const C&c){int s=0;for(int i=1;i<11;i++)s+=c[i];return s;}
struct Dist{double p[6];};// 17..21,bust
void deal(C&s,int n,int hard,bool ace,double pr,int excl,Dist&d){
 int t=hard;bool soft=false; if(ace&&hard+10<=21){t=hard+10;soft=true;}
 if(excl<0&&(t>17||(t==17&&!(soft&&H17)))){d.p[t>21?5:t-17]+=pr;return;}
 int m=n-(excl>0?s[excl]:0);
 for(int i=1;i<11;i++){if(i==excl||!s[i])continue;double q=pr*s[i]/m;s[i]--;deal(s,n-1,hard+i,ace||i==1,q,-1,d);s[i]++;}
}
struct An{C shoe;int up;map<C,Dist> dm;map<C,double> hm;
 Dist& D(const C&h){auto it=dm.find(h);if(it!=dm.end())return it->second;C s=shoe;for(int i=1;i<11;i++)s[i]-=h[i];Dist d{};
  deal(s,tot(s),up,up==1,1,up==1?10:up==10?1:0,d);return dm[h]=d;}
 int T(const C&h){int t=0;for(int i=1;i<11;i++)t+=i*h[i];if(h[1]&&t+10<=21)t+=10;return t;}
 double stand(const C&h){int t=T(h);if(t>21)return -1;Dist&d=D(h);double e=d.p[5];for(int k=0;k<5;k++)e+=(t>17+k?1:t<17+k?-1:0)*d.p[k];return e;}
 double hit(const C&h){auto it=hm.find(h);if(it!=hm.end())return it->second;double e=0;int n=0;C s=shoe;for(int i=1;i<11;i++){s[i]-=h[i];n+=s[i];}
  C g=h;for(int i=1;i<11;i++)if(s[i]>0){g[i]++;double v=T(g)>21?-1:max(stand(g),hit(g));e+=v*s[i]/n;g[i]--;}return hm[h]=e;}
 double dbl(const C&h){double e=0;int n=0;C s=shoe;for(int i=1;i<11;i++){s[i]-=h[i];n+=s[i];}C g=h;for(int i=1;i<11;i++)if(s[i]>0){g[i]++;e+=2*stand(g)*s[i]/n;g[i]--;}return e;}
};
double splitEV(C shoe,int up,int r,bool das){An b;b.shoe=shoe;b.up=up;b.shoe[r]--;C h{};h[r]=1;double e=0;int n=tot(b.shoe)-1;
 for(int i=1;i<11;i++){int k=b.shoe[i]-(i==r);if(k<=0)continue;h[i]++;double v=b.stand(h);if(r!=1){v=max(v,b.hit(h));if(das)v=max(v,b.dbl(h));}e+=v*k/n;h[i]--;}return 2*e;}
int main(int c,char**v){int nd=atoi(v[1]);H17=atoi(v[2]);
 vector<array<double,5>> z; string rows[3][32];
 map<string,array<string,10>> out[2]; vector<string> ord; map<string,string> close;
 for(int ui=0;ui<10;ui++){int up=ui==9?1:ui+2;An a;for(int i=1;i<10;i++)a.shoe[i]=4*nd;a.shoe[10]=16*nd;a.shoe[0]=0;a.shoe[up]--;a.up=up;
  auto dec=[&](string nm,vector<pair<C,double>> hs,int pr){double S=0,H=0,D=0,W=0;for(auto&[h,w]:hs){W+=w;S+=w*a.stand(h);H+=w*a.hit(h);D+=w*a.dbl(h);}S/=W;H/=W;D/=W;
   for(int das=0;das<2;das++){double P=pr?splitEV(a.shoe,up,pr,das):-9;double b=max(S,H);char fb=S>H?'S':'H';string r;double best=b;
    if(P>max(b,D)){r="P";best=P;}else if(D>b){r=fb=='S'?"d":"D";best=D;}else r=string(1,fb);
    if(best<-.5)r=r=="P"?"p":r=="S"?"r":"R";
    out[das][nm][ui]=r; vector<double> q{S,H,D,P,-.5};sort(q.rbegin(),q.rend());if(q[0]-q[1]<.006){char bf[60];sprintf(bf," %s/%d%s:%.4f",nm.c_str(),up,das?"das":"",q[0]-q[1]);close[nm]+=bf;}}
   if(ui==0)ord.push_back(nm);};
  for(int t=5;t<=17;t++){vector<pair<C,double>> hs;for(int i=2;i<=10;i++){int j=t-i;if(j<=i||j>10)continue;C h{};h[i]++;h[j]++;hs.push_back({h,(double)a.shoe[i]*a.shoe[j]});}dec("H"+to_string(t),hs,0);}
  for(int k=2;k<10;k++){C h{};h[1]=1;h[k]=1;dec("A"+to_string(k),{{h,1}},0);}
  for(int k=1;k<11;k++){C h{};h[k]=2;dec("P"+to_string(k),{{h,1}},k);}
 }
 for(auto&n:ord){printf("%-4s",n.c_str());for(int d=0;d<2;d++){for(auto&x:out[d][n])printf("%s",x.c_str());printf("  ");}printf("%s\n",close[n].c_str());}
}
